package br.com.victorsfec.projetofinal.espiao;

import br.com.victorsfec.projetofinal.shared.Alert;
import br.com.victorsfec.projetofinal.shared.ChatProtocol;
import br.com.victorsfec.projetofinal.shared.SuspiciousWords;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.function.Consumer;

/** O Espião é o intermediário de todas as mensagens e mantém a ordem do chat. */
public final class EspiaoServer implements AutoCloseable {
    private static final int MAX_CLIENTS = 32;

    private final ServerSocket listener;
    private final Set<Socket> sockets = new HashSet<>();
    private final Map<String, Client> clients = new HashMap<>();
    private final Consumer<String> log;
    private final AlertDispatcher dispatcher;
    private Set<String> words;
    private boolean closed;

    public EspiaoServer(String bind, int port, String rmiHost, int rmiPort, String rules, Consumer<String> log)
            throws IOException {
        words = Set.copyOf(SuspiciousWords.parse(rules));
        this.log = log;
        listener = new ServerSocket();
        try {
            listener.bind(new InetSocketAddress(bind, port));
        } catch (IOException error) {
            listener.close();
            throw error;
        }
        dispatcher = new AlertDispatcher(rmiHost, rmiPort, log);
        Thread.ofVirtual().name("aceitar-clientes").start(this::acceptClients);
    }

    public int port() {
        return listener.getLocalPort();
    }

    public synchronized void updateWords(String rules) {
        words = Set.copyOf(SuspiciousWords.parse(rules));
    }

    private void acceptClients() {
        while (!listener.isClosed()) {
            try {
                Socket socket = listener.accept();
                synchronized (this) {
                    if (closed || sockets.size() >= MAX_CLIENTS) {
                        closeSocket(socket);
                        continue;
                    }
                    sockets.add(socket);
                    Thread.ofVirtual().name("ler-cliente-chat").start(() -> handle(socket));
                }
            } catch (IOException error) {
                if (!listener.isClosed()) log.accept("Falha no servidor TCP: " + error.getMessage());
                close();
            }
        }
    }

    private void handle(Socket socket) {
        Client client = null;
        try {
            socket.setSoTimeout(5000);
            var input = new DataInputStream(socket.getInputStream());
            var output = new DataOutputStream(socket.getOutputStream());
            String name;
            try {
                name = ChatProtocol.name(input.readUTF());
            } catch (IllegalArgumentException invalid) {
                output.writeUTF(invalid.getMessage());
                return;
            }
            client = new Client(name, socket, output);
            if (!register(client)) {
                output.writeUTF("Esse nome já está em uso.");
                return;
            }
            output.writeUTF(ChatProtocol.ACCEPTED);
            socket.setSoTimeout(0);
            Thread writer = Thread.ofVirtual().name("escrever-cliente-chat").start(client::write);
            try {
                while (!socket.isClosed()) {
                    String text = input.readUTF();
                    try {
                        relay(client, ChatProtocol.message(text));
                    } catch (IllegalArgumentException invalid) {
                        offer(client, "Sistema · " + invalid.getMessage());
                    }
                }
            } finally {
                writer.interrupt();
            }
        } catch (IOException disconnected) {
            // EOF e falhas de transporte removem a conexão no mesmo ponto.
        } finally {
            closeSocket(socket);
            synchronized (this) {
                sockets.remove(socket);
                if (client != null && clients.remove(client.key, client) && !closed) {
                    broadcast("Sistema · " + client.name + " saiu da sala.");
                }
            }
        }
    }

    private synchronized boolean register(Client client) {
        if (closed || clients.putIfAbsent(client.key, client) != null) return false;
        broadcast("Sistema · " + client.name + " entrou na sala.");
        return true;
    }

    private synchronized void relay(Client client, String message) {
        if (closed) return;
        broadcast(client.name + " · " + message);
        List<String> matches = SuspiciousWords.find(message, words);
        if (!matches.isEmpty()) {
            Alert alert = new Alert(UUID.randomUUID(), Instant.now(), client.name, message, matches);
            log.accept("Detectado · " + client.name + " · " + alert.words());
            dispatcher.enqueue(alert);
        }
    }

    /** Executado sob o monitor do servidor. E/S de rede fica na thread de cada cliente. */
    private void broadcast(String message) {
        clients.values().forEach(client -> offer(client, message));
        log.accept(message);
    }

    private static void offer(Client client, String message) {
        if (!client.outbox.offer(message)) closeSocket(client.socket);
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        dispatcher.close();
        try { listener.close(); } catch (IOException error) { log.accept(error.getMessage()); }
        // Os leitores removerão suas conexões quando observarem o encerramento.
        new ArrayList<>(sockets).forEach(EspiaoServer::closeSocket);
    }

    private static void closeSocket(Socket socket) {
        try { socket.close(); } catch (IOException ignored) { }
    }

    private static final class Client {
        final String name;
        final String key;
        final Socket socket;
        final DataOutputStream output;
        final ArrayBlockingQueue<String> outbox = new ArrayBlockingQueue<>(128);

        Client(String name, Socket socket, DataOutputStream output) {
            this.name = name;
            this.key = name.toLowerCase(Locale.ROOT);
            this.socket = socket;
            this.output = output;
        }

        void write() {
            try {
                while (!socket.isClosed()) output.writeUTF(outbox.take());
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } catch (IOException disconnected) {
                closeSocket(socket);
            }
        }
    }
}
