package br.com.victorsfec.projetofinal;

import br.com.victorsfec.projetofinal.chat.ChatConnection;
import br.com.victorsfec.projetofinal.mediador.AlertSubscriber;
import br.com.victorsfec.projetofinal.mom.MomGateway;
import br.com.victorsfec.projetofinal.shared.Alert;
import br.com.victorsfec.projetofinal.shared.SuspiciousWords;
import br.com.victorsfec.projetofinal.espiao.EspiaoServer;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Exercita o caminho real TCP → RMI → publicação e assinatura JMS/TCP. */
public final class AppTest {
    private static final String HOST = "127.0.0.1";
    private static final String SUBSCRIBER = "mediador-teste";
    private static int checks;

    public static void main(String[] args) throws Exception {
        check(SuspiciousWords.parse("Ação, AÇA\u0303O, sigilo").equals(List.of("ação", "sigilo")), "normalização NFC");
        check(SuspiciousWords.find("SIGILOS, SIGILO, sigilo, ação, acao", Set.of("sigilo", "ação"))
                .equals(List.of("sigilo", "ação")), "palavras inteiras, acentos e deduplicação");
        check(SuspiciousWords.find("urgente_1 e superurgente", Set.of("urgente")).isEmpty(), "limites dos tokens");

        System.setProperty("java.rmi.server.hostname", HOST);
        int rmiPort;
        try (ServerSocket reservation = new ServerSocket(0)) {
            rmiPort = reservation.getLocalPort();
        }
        Path data = Files.createTempDirectory("ppd-final-kahadb-");
        LinkedBlockingQueue<String> events = new LinkedBlockingQueue<>();
        try (EspiaoServer espiao = new EspiaoServer(HOST, 0, HOST, rmiPort, "urgente, ação", events::add);
             ChatConnection ana = new ChatConnection(HOST, espiao.port(), "Ana");
             ChatConnection beto = new ChatConnection(HOST, espiao.port(), "Beto")) {
            check(receive(ana).contains("Ana entrou"), "entrada do primeiro cliente");
            check(receive(ana).contains("Beto entrou"), "entrada avisada para a sala");
            check(receive(beto).contains("Beto entrou"), "confirmação do segundo cliente");
            try (ChatConnection duplicate = new ChatConnection(HOST, espiao.port(), "ana")) {
                throw new AssertionError("Servidor aceitou dois nomes iguais.");
            } catch (IOException expected) {
                check(expected.getMessage().contains("em uso"), "nome duplicado");
            }

            try (MomGateway gateway = new MomGateway(rmiPort, "tcp://127.0.0.1:0", data)) {
                String url = gateway.localBrokerUrl();
                try (AlertSubscriber mediador = new AlertSubscriber(url, SUBSCRIBER);
                     AlertSubscriber second = new AlertSubscriber(url, SUBSCRIBER + "-2")) {
                    relay(ana, beto, ana, "Ana", "Tudo bem? A reunião é superurgente.");
                    check(!mediador.receive(350, unusable(), AppTest::unexpected), "mensagem comum fica no chat");
                    relay(ana, beto, beto, "Beto", "URGENTE! Planejar a ação. Urgente!");
                    Alert first = alert(mediador);
                    Alert copy = alert(second);
                    check(first.equals(copy), "dois subscribers recebem a mesma publicação");
                    check(first.sender().equals("Beto") && first.text().equals("URGENTE! Planejar a ação. Urgente!")
                            && first.matches().equals(List.of("urgente", "ação")), "conteúdo do alerta RMI/JMS");
                    check(!mediador.receive(350, unusable(), AppTest::unexpected), "um alerta por mensagem");

                    espiao.updateWords("sigilo");
                    try {
                        espiao.updateWords("frase proibida");
                        throw new AssertionError("Uma frase foi aceita.");
                    } catch (IllegalArgumentException expected) {
                        checks++;
                    }
                    relay(ana, beto, ana, "Ana", "Era urgente ontem.");
                    check(!mediador.receive(350, unusable(), AppTest::unexpected), "regra anterior foi removida");
                    relay(ana, beto, ana, "Ana", "SIGILO agora.");
                    check(alert(mediador).matches().equals(List.of("sigilo")), "regra atualizada sem reiniciar");
                    check(alert(second).text().equals("SIGILO agora."), "assinaturas independentes");
                }
                relay(ana, beto, beto, "Beto", "Material em sigilo para o Mediador offline.");
                check(logged(events, "Publicado no MOM · Beto · sigilo"), "publicação concluída sem Mediador ativo");
            }

            relay(ana, beto, ana, "Ana", "Sigilo durante a queda do MOM.");
            check(logged(events, "MOM indisponível."), "falha do MOM não bloqueia o chat");
            try (MomGateway restarted = new MomGateway(rmiPort, "tcp://127.0.0.1:0", data);
                 AlertSubscriber mediador = new AlertSubscriber(restarted.localBrokerUrl(), SUBSCRIBER)) {
                check(alert(mediador).text().contains("Mediador offline"), "assinatura durável sobrevive ao reinício");
                check(alert(mediador).text().contains("queda do MOM"), "Espião tenta novamente após a falha RMI");
                check(!mediador.receive(350, unusable(), AppTest::unexpected), "alertas confirmados não reaparecem");
            }

            espiao.updateWords("");
            relay(ana, beto, beto, "Beto", "Sigilo com monitoramento vazio.");
            beto.close();
            check(receive(ana).contains("Beto saiu"), "saída notificada à sala");
            espiao.close();
            try {
                receive(ana);
                throw new AssertionError("Servidor fechado ainda mantém cliente ativo.");
            } catch (IOException expected) {
                checks++;
            }
        } finally {
            try (var paths = Files.walk(data)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        System.out.println("OK: " + checks + " verificações do Projeto Final.");
    }

    private static boolean logged(LinkedBlockingQueue<String> events, String prefix) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        while (System.nanoTime() < until) {
            String event = events.poll(250, TimeUnit.MILLISECONDS);
            if (event != null && event.startsWith(prefix)) return true;
        }
        return false;
    }

    private static void relay(ChatConnection first, ChatConnection second, ChatConnection sender,
                              String name, String text) throws Exception {
        sender.send(text);
        String line = name + " · " + text;
        check(receive(first).equals(line) && receive(second).equals(line), "entrega a ambos, incluindo o autor: " + text);
    }

    private static String receive(ChatConnection client) throws Exception {
        FutureTask<String> read = new FutureTask<>(client::receive);
        Thread.startVirtualThread(read);
        try {
            return read.get(5, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException error) {
            if (error.getCause() instanceof IOException io) throw io;
            throw error;
        } finally {
            read.cancel(true);
        }
    }

    private static Alert alert(AlertSubscriber mediador) throws Exception {
        List<Alert> result = new java.util.ArrayList<>(1);
        check(mediador.receive(15000, result::add, AppTest::unexpected) && !result.isEmpty(), "alerta recebido por JMS");
        return result.getFirst();
    }

    private static Consumer<Alert> unusable() {
        return alert -> { throw new AssertionError("Alerta inesperado: " + alert); };
    }

    private static void unexpected(String warning) {
        throw new AssertionError(warning);
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
}
