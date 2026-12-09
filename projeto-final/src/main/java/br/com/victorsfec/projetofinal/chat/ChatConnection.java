package br.com.victorsfec.projetofinal.chat;

import br.com.victorsfec.projetofinal.shared.ChatProtocol;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

public final class ChatConnection implements AutoCloseable {
    private final Socket socket;
    private final DataInputStream input;
    private final DataOutputStream output;

    public ChatConnection(String host, int port, String name) throws IOException {
        String nickname = ChatProtocol.name(name);
        socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), 3000);
            socket.setSoTimeout(5000);
            input = new DataInputStream(socket.getInputStream());
            output = new DataOutputStream(socket.getOutputStream());
            output.writeUTF(nickname);
            String response = input.readUTF();
            if (!response.equals(ChatProtocol.ACCEPTED)) throw new IOException(response);
            socket.setSoTimeout(0);
        } catch (IOException | RuntimeException error) {
            close();
            throw error;
        }
    }

    public synchronized void send(String text) throws IOException {
        output.writeUTF(ChatProtocol.message(text));
    }

    public String receive() throws IOException {
        return input.readUTF();
    }

    @Override public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
