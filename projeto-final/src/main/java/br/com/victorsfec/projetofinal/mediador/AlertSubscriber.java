package br.com.victorsfec.projetofinal.mediador;

import br.com.victorsfec.projetofinal.mom.AlertTopic;
import br.com.victorsfec.projetofinal.shared.Alert;
import jakarta.jms.Connection;
import jakarta.jms.JMSException;
import jakarta.jms.Message;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Session;
import java.util.function.Consumer;

/** Assinatura durável do Mediador. Os alertas são confirmados depois da entrega ao consumidor. */
public final class AlertSubscriber implements AutoCloseable {
    private final Connection connection;
    private final Session session;
    private final MessageConsumer consumer;

    public AlertSubscriber(String url, String clientId) throws JMSException {
        if (!clientId.matches("[\\p{L}\\p{N}._-]{1,64}")) {
            throw new IllegalArgumentException("Identificador JMS inválido. Use de 1 a 64 letras, números, pontos, hífens ou sublinhados.");
        }
        connection = AlertTopic.connect(url);
        try {
            connection.setClientID(clientId);
            session = connection.createSession(true, Session.SESSION_TRANSACTED);
            consumer = session.createDurableConsumer(session.createTopic(AlertTopic.TOPIC), AlertTopic.SUBSCRIPTION);
            connection.start();
        } catch (JMSException | RuntimeException error) {
            close();
            throw error;
        }
    }

    public boolean receive(long timeout, Consumer<Alert> display, Consumer<String> report) throws JMSException {
        Message message = consumer.receive(timeout);
        if (message == null) return false;
        Alert alert = null;
        try {
            alert = AlertTopic.decode(message);
        } catch (JMSException | RuntimeException malformed) {
            report.accept("O tópico recebeu um alerta inválido.");
        }
        if (alert != null) display.accept(alert);
        session.commit();
        return true;
    }

    @Override public void close() {
        try { connection.close(); } catch (JMSException error) { System.err.println(error.getMessage()); }
    }
}
