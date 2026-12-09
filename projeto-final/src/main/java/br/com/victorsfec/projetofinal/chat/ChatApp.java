package br.com.victorsfec.projetofinal.chat;

import br.com.victorsfec.projetofinal.shared.ChatProtocol;
import br.com.victorsfec.projetofinal.ui.Ui;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public final class ChatApp {
    private final JTextField name = new JTextField(9);
    private final JTextField host = new JTextField("127.0.0.1", 9);
    private final JTextField port = new JTextField(Integer.toString(ChatProtocol.PORT), 4);
    private final JButton connect = Ui.button("Conectar", true);
    private final JTextArea history = Ui.text();
    private final JTextField message = new JTextField();
    private final JButton send = Ui.button("Enviar", true);
    private final JLabel status = new JLabel("Desconectado");
    private final ExecutorService sender = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());
    private ChatConnection connection;

    JPanel panel() {
        JPanel configuration = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        configuration.setBackground(Color.WHITE);
        configuration.add(Ui.label("Nome", name));
        configuration.add(name);
        configuration.add(Ui.label("Espião", host));
        configuration.add(host);
        configuration.add(Ui.label("Porta", port));
        configuration.add(port);
        configuration.add(connect);

        JPanel conversation = Ui.surface();
        conversation.add(Ui.scroll(history), BorderLayout.CENTER);
        JPanel input = Ui.surface();
        input.setLayout(new BorderLayout(8, 0));
        message.getAccessibleContext().setAccessibleName("Mensagem");
        message.setToolTipText("Digite a mensagem e pressione Enter.");
        input.add(message, BorderLayout.CENTER);
        input.add(send, BorderLayout.EAST);
        conversation.add(input, BorderLayout.SOUTH);

        JPanel body = Ui.surface();
        body.add(Ui.card("Conexão TCP", configuration), BorderLayout.NORTH);
        body.add(Ui.card("Conversa", conversation), BorderLayout.CENTER);
        connect.addActionListener(event -> toggleConnection());
        send.addActionListener(event -> sendMessage());
        message.addActionListener(event -> sendMessage());
        controls(false);
        return Ui.page("Chat", "As mensagens desta sala passam pelo Espião.", body, status, 740, 510);
    }

    private void controls(boolean online) {
        name.setEnabled(!online);
        host.setEnabled(!online);
        port.setEnabled(!online);
        message.setEnabled(online);
        send.setEnabled(online);
        connect.setText(online ? "Desconectar" : "Conectar");
        connect.setEnabled(true);
    }

    private void toggleConnection() {
        if (connection != null) {
            disconnect(connection, "Você saiu da sala.", Ui.MUTED);
            return;
        }
        try {
            String nickname = ChatProtocol.name(name.getText());
            String server = Ui.host(host.getText());
            int serverPort = Ui.port(port.getText());
            name.setEnabled(false);
            host.setEnabled(false);
            port.setEnabled(false);
            connect.setEnabled(false);
            Ui.status(status, "Conectando…", Ui.MUTED);
            Thread.startVirtualThread(() -> open(server, serverPort, nickname));
        } catch (IllegalArgumentException invalid) {
            Ui.status(status, Ui.error(invalid), Ui.ERROR);
        }
    }

    private void open(String server, int serverPort, String nickname) {
        final ChatConnection channel;
        try {
            channel = new ChatConnection(server, serverPort, nickname);
        } catch (IOException | RuntimeException error) {
            SwingUtilities.invokeLater(() -> {
                controls(false);
                Ui.status(status, "Falha na conexão · " + Ui.error(error), Ui.ERROR);
            });
            return;
        }
        SwingUtilities.invokeLater(() -> {
            connection = channel;
            history.setText("");
            controls(true);
            Ui.status(status, "Conectado como " + nickname + " · " + server + ":" + serverPort, Ui.ACCENT);
            message.requestFocusInWindow();
        });
        try (channel) {
            while (true) {
                String event = channel.receive();
                SwingUtilities.invokeLater(() -> {
                    if (connection == channel) Ui.append(history, event);
                });
            }
        } catch (IOException error) {
            SwingUtilities.invokeLater(() -> disconnect(channel, "Conexão encerrada pelo servidor.", Ui.ERROR));
        }
    }

    private void sendMessage() {
        ChatConnection channel = connection;
        if (channel == null) return;
        try {
            String text = ChatProtocol.message(message.getText());
            message.setText("");
            sender.submit(() -> {
                try { channel.send(text); }
                catch (IOException error) {
                    SwingUtilities.invokeLater(() -> disconnect(channel, "Falha no envio · " + Ui.error(error), Ui.ERROR));
                }
            });
        } catch (IllegalArgumentException invalid) {
            Ui.status(status, Ui.error(invalid), Ui.ERROR);
        }
    }

    private void disconnect(ChatConnection channel, String reason, Color color) {
        if (connection != channel) return;
        channel.close();
        connection = null;
        controls(false);
        Ui.status(status, reason, color);
    }

    public static void main(String[] args) {
        Ui.launch(() -> Ui.show("Projeto Final | Chat", new ChatApp().panel(), 680, 390));
    }
}
