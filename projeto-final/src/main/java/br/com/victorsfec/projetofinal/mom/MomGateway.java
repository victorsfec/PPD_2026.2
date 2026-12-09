package br.com.victorsfec.projetofinal.mom;

import br.com.victorsfec.projetofinal.shared.Alert;
import br.com.victorsfec.projetofinal.shared.AlertService;
import br.com.victorsfec.projetofinal.shared.RmiSockets;
import jakarta.jms.Connection;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSException;
import jakarta.jms.MessageProducer;
import jakarta.jms.Session;
import java.nio.file.Path;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.CountDownLatch;
import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.store.kahadb.KahaDBPersistenceAdapter;

/** Serviço RMI instalado na máquina do MOM. Cada chamada publica um alerta via JMS. */
public final class MomGateway implements AlertService, AutoCloseable {
    private final BrokerService broker;
    private final String brokerUrl;
    private Registry registry;
    private Connection connection;
    private Session session;
    private MessageProducer producer;
    private boolean closed;

    public MomGateway(int rmiPort, String bind, Path dataDirectory) throws Exception {
        broker = new BrokerService();
        broker.setBrokerName("projeto-final");
        broker.setPersistent(true);
        broker.setUseJmx(false);
        broker.setUseShutdownHook(false);
        broker.setDataDirectoryFile(dataDirectory.resolve("broker").toFile());
        broker.getSystemUsage().getMemoryUsage().setLimit(64L * 1024 * 1024);
        broker.getSystemUsage().getStoreUsage().setLimit(512L * 1024 * 1024);
        broker.getSystemUsage().getTempUsage().setLimit(128L * 1024 * 1024);
        var storage = new KahaDBPersistenceAdapter();
        storage.setDirectory(dataDirectory.toFile());
        broker.setPersistenceAdapter(storage);
        broker.getSystemUsage().setSendFailIfNoSpaceAfterTimeout(4000);
        try {
            var connector = broker.addConnector(bind);
            broker.start();
            if (!broker.waitUntilStarted()) throw new IllegalStateException("ActiveMQ não iniciou.");
            // O adaptador roda junto do broker. O Mediador usa o endereço TCP da máquina.
            brokerUrl = "tcp://127.0.0.1:" + connector.getConnectUri().getPort();
            connectPublisher();
            RmiSockets sockets = new RmiSockets();
            registry = LocateRegistry.createRegistry(rmiPort, sockets, null);
            var stub = UnicastRemoteObject.exportObject(this, rmiPort, sockets, null);
            registry.rebind(BINDING, stub);
        } catch (Exception error) {
            try { close(); } catch (Exception cleanup) { error.addSuppressed(cleanup); }
            throw error;
        }
    }

    public String localBrokerUrl() {
        return brokerUrl;
    }

    private void connectPublisher() throws JMSException {
        connection = AlertTopic.connect(brokerUrl);
        session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        producer = session.createProducer(session.createTopic(AlertTopic.TOPIC));
        producer.setDeliveryMode(DeliveryMode.PERSISTENT);
    }

    /** Uma sessão JMS é compartilhada em série pelas chamadas RMI concorrentes. */
    @Override public synchronized void publish(String id, long time, String sender, String message, String words)
            throws RemoteException {
        if (closed) throw new RemoteException("Gateway encerrado.");
        final Alert alert;
        try {
            alert = Alert.fromFields(id, time, sender, message, words);
        } catch (RuntimeException invalid) {
            throw new RemoteException("Dados do alerta inválidos.");
        }
        try {
            if (connection == null) connectPublisher();
            producer.send(AlertTopic.encode(session, alert));
        } catch (JMSException error) {
            disconnectPublisher();
            throw new RemoteException("Falha ao publicar no tópico.", error);
        }
    }

    private void disconnectPublisher() {
        if (connection != null) {
            try { connection.close(); } catch (JMSException error) { System.err.println(error.getMessage()); }
        }
        connection = null;
        producer = null;
        session = null;
    }

    @Override public synchronized void close() throws Exception {
        if (closed) return;
        closed = true;
        if (registry != null) {
            UnicastRemoteObject.unexportObject(registry, true);
            try { UnicastRemoteObject.unexportObject(this, true); } catch (java.rmi.NoSuchObjectException ignored) { }
        }
        disconnectPublisher();
        broker.stop();
        broker.waitUntilStopped();
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 4 || (args.length > 0 && args[0].equals("--help"))) {
            System.out.println("Uso: java -jar projeto-final-1.0-mom.jar [host-anunciado] [porta-rmi] [porta-jms] [diretorio-dados]");
            return;
        }
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int rmi = args.length > 1 ? Integer.parseInt(args[1]) : AlertService.PORT;
        int jms = args.length > 2 ? Integer.parseInt(args[2]) : AlertTopic.PORT;
        Path data = args.length > 3 ? Path.of(args[3]) : Path.of("dados-mom");
        if (rmi < 1 || rmi > 65535 || jms < 1 || jms > 65535 || rmi == jms) {
            throw new IllegalArgumentException("Informe duas portas distintas entre 1 e 65535.");
        }
        System.setProperty("java.rmi.server.hostname", host);
        String bind = "tcp://0.0.0.0:" + jms;
        var gateway = new MomGateway(rmi, bind, data);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { gateway.close(); } catch (Exception error) { System.err.println(error.getMessage()); }
        }, "encerrar-mom"));
        System.out.printf("RMI %s:%d | JMS tcp://%s:%d | Tópico %s%n", host, rmi, host, jms, AlertTopic.TOPIC);
        System.out.println("Armazenamento: " + data.toAbsolutePath() + " | Ctrl+C encerra.");
        new CountDownLatch(1).await();
    }
}
