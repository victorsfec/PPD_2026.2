package br.com.victorsfec.projetofinal.mom;

import br.com.victorsfec.projetofinal.shared.Alert;
import jakarta.jms.Connection;
import jakarta.jms.JMSException;
import jakarta.jms.MapMessage;
import jakarta.jms.Message;
import jakarta.jms.Session;
import java.net.URI;
import org.apache.activemq.ActiveMQConnectionFactory;

public final class AlertTopic {
    public static final int PORT = 61616;
    public static final String URL = "tcp://127.0.0.1:" + PORT;
    public static final String TOPIC = "ppd.projeto-final.alertas";
    public static final String SUBSCRIPTION = "alertas-do-chat";
    public static final String MEDIADOR = "mediador-projeto-final";

    private AlertTopic() { }

    public static Connection connect(String url) throws JMSException {
        URI address = URI.create(url);
        if (!"tcp".equals(address.getScheme()) || address.getHost() == null || address.getPort() <= 0
                || address.getPort() > 65535 || !address.getPath().isEmpty() || address.getQuery() != null
                || address.getUserInfo() != null || address.getFragment() != null) {
            throw new IllegalArgumentException("Use uma URL TCP no formato tcp://host:porta.");
        }
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(url
                + "?connectionTimeout=2500&soWriteTimeout=5000");
        factory.setConnectResponseTimeout(3500);
        factory.setSendTimeout(5000);
        factory.setAlwaysSyncSend(true);
        return factory.createConnection();
    }

    public static MapMessage encode(Session session, Alert alert) throws JMSException {
        MapMessage message = session.createMapMessage();
        message.setString("id", alert.id().toString());
        message.setLong("time", alert.time().toEpochMilli());
        message.setString("sender", alert.sender());
        message.setString("text", alert.text());
        message.setString("words", alert.words());
        return message;
    }

    public static Alert decode(Message message) throws JMSException {
        if (!(message instanceof MapMessage fields)) throw new IllegalArgumentException("Tipo de alerta desconhecido.");
        return Alert.fromFields(fields.getString("id"), fields.getLong("time"), fields.getString("sender"),
                fields.getString("text"), fields.getString("words"));
    }
}
