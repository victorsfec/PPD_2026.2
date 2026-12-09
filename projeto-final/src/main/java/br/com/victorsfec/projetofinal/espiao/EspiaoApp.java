package br.com.victorsfec.projetofinal.espiao;

import br.com.victorsfec.projetofinal.shared.AlertService;
import br.com.victorsfec.projetofinal.shared.ChatProtocol;
import br.com.victorsfec.projetofinal.shared.SuspiciousWords;
import br.com.victorsfec.projetofinal.ui.Ui;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.util.concurrent.CountDownLatch;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public final class EspiaoApp {
    private final JTextField chatPort = new JTextField(Integer.toString(ChatProtocol.PORT), 5);
    private final JTextField rmiHost = new JTextField("127.0.0.1", 11);
    private final JTextField rmiPort = new JTextField(Integer.toString(AlertService.PORT), 5);
    private final JTextField words = new JTextField();
    private final JTextArea events = Ui.text();
    private final JLabel status = new JLabel("Servidor parado");
    private final JButton toggle = Ui.button("Iniciar servidor", true);
    private final JButton apply = Ui.button("Aplicar palavras", true);
    private EspiaoServer server;
    private int generation;

    JPanel panel() {
        JPanel config = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        config.setBackground(Color.WHITE);
        config.add(Ui.label("Porta do chat", chatPort));
        config.add(chatPort);
        config.add(Ui.label("Host do MOM", rmiHost));
        config.add(rmiHost);
        config.add(Ui.label("Porta RMI", rmiPort));
        config.add(rmiPort);
        config.add(toggle);

        JPanel rules = new JPanel(new BorderLayout(8, 6));
        rules.setBackground(Color.WHITE);
        words.getAccessibleContext().setAccessibleName("Palavras suspeitas");
        rules.add(words, BorderLayout.CENTER);
        rules.add(apply, BorderLayout.EAST);
        var help = new JLabel("Separe palavras inteiras com vírgulas. Exemplo: urgente, sigilo");
        help.setForeground(Ui.MUTED);
        rules.add(help, BorderLayout.SOUTH);
        apply.setEnabled(false);
        apply.addActionListener(event -> applyWords());
        words.addActionListener(event -> { if (server != null) applyWords(); });
        toggle.addActionListener(event -> toggleServer());

        JPanel setup = Ui.surface();
        setup.add(Ui.card("Servidores TCP e RMI", config), BorderLayout.NORTH);
        setup.add(Ui.card("Palavras suspeitas", rules), BorderLayout.CENTER);
        JPanel body = Ui.surface();
        body.add(setup, BorderLayout.NORTH);
        body.add(Ui.card("Atividade da sala e alertas", Ui.scroll(events)), BorderLayout.CENTER);
        return Ui.page("Espião", "Intermedeia a conversa e envia alertas ao MOM por RMI.", body, status, 810, 600);
    }

    private void applyWords() {
        try {
            String input = words.getText();
            int count = SuspiciousWords.parse(input).size();
            server.updateWords(input);
            Ui.append(events, "Palavras em monitoramento: " + count);
            Ui.status(status, "Servidor ativo · " + count + " palavras em monitoramento", Ui.ACCENT);
        } catch (IllegalArgumentException invalid) {
            Ui.status(status, Ui.error(invalid), Ui.ERROR);
        }
    }

    private void controls(boolean running, boolean busy) {
        chatPort.setEnabled(!running && !busy);
        rmiHost.setEnabled(!running && !busy);
        rmiPort.setEnabled(!running && !busy);
        words.setEnabled(!busy);
        toggle.setEnabled(!busy);
        apply.setEnabled(running && !busy);
        toggle.setText(running ? "Parar servidor" : "Iniciar servidor");
    }

    private void toggleServer() {
        if (server != null) {
            EspiaoServer running = server;
            server = null;
            generation++;
            controls(false, true);
            Ui.status(status, "Encerrando…", Ui.MUTED);
            Thread.startVirtualThread(() -> {
                running.close();
                SwingUtilities.invokeLater(() -> {
                    controls(false, false);
                    Ui.append(events, "Servidor encerrado.");
                    Ui.status(status, "Servidor parado", Ui.MUTED);
                });
            });
            return;
        }
        try {
            int tcp = Ui.port(chatPort.getText());
            int rmi = Ui.port(rmiPort.getText());
            String host = Ui.host(rmiHost.getText());
            String input = words.getText();
            int count = SuspiciousWords.parse(input).size();
            int current = ++generation;
            controls(false, true);
            Ui.status(status, "Iniciando…", Ui.MUTED);
            Thread.startVirtualThread(() -> {
                try {
                    EspiaoServer opened = new EspiaoServer("0.0.0.0", tcp, host, rmi, input, text ->
                            SwingUtilities.invokeLater(() -> { if (generation == current) Ui.append(events, text); }));
                    SwingUtilities.invokeLater(() -> {
                        server = opened;
                        controls(true, false);
                        Ui.append(events, "Servidor ativo · TCP " + tcp + " · RMI " + host + ":" + rmi);
                        Ui.status(status, "Servidor ativo · " + count + " palavras em monitoramento", Ui.ACCENT);
                    });
                } catch (Exception error) {
                    SwingUtilities.invokeLater(() -> {
                        controls(false, false);
                        Ui.status(status, "Falha ao iniciar · " + Ui.error(error), Ui.ERROR);
                    });
                }
            });
        } catch (IllegalArgumentException invalid) {
            Ui.status(status, Ui.error(invalid), Ui.ERROR);
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            Ui.launch(() -> Ui.show("Projeto Final | Espião", new EspiaoApp().panel(), 755, 425));
            return;
        }
        if (args.length != 5 || !args[0].equals("--console")) {
            System.out.println("Uso: java -jar projeto-final-1.0-espiao.jar --console <porta-chat> <host-mom> <porta-rmi> <palavras>");
            return;
        }
        EspiaoServer server = new EspiaoServer("0.0.0.0", Ui.port(args[1]), Ui.host(args[2]), Ui.port(args[3]),
                args[4], System.out::println);
        Runtime.getRuntime().addShutdownHook(new Thread(server::close));
        System.out.println("Espião ativo na porta TCP " + server.port());
        new CountDownLatch(1).await();
    }
}
