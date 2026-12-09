package br.com.victorsfec.projetofinal.espiao;

import br.com.victorsfec.projetofinal.shared.Alert;
import br.com.victorsfec.projetofinal.shared.AlertService;
import br.com.victorsfec.projetofinal.shared.RmiSockets;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.function.Consumer;

/** Mantém a comunicação RMI fora do processamento das mensagens do chat. */
final class AlertDispatcher implements AutoCloseable {
    private final ArrayBlockingQueue<Alert> pending = new ArrayBlockingQueue<>(256);
    private final Consumer<String> log;
    private final Thread worker;

    AlertDispatcher(String host, int port, Consumer<String> log) {
        this.log = log;
        worker = Thread.ofVirtual().name("enviar-alertas-rmi").start(() -> dispatch(host, port));
    }

    void enqueue(Alert alert) {
        if (!pending.offer(alert)) {
            log.accept("Fila RMI cheia. Alerta descartado: " + alert.id());
        }
    }

    private void dispatch(String host, int port) {
        AlertService service = null;
        try {
            while (!Thread.currentThread().isInterrupted()) {
                Alert alert = pending.take();
                boolean reportedFailure = false;
                while (!Thread.currentThread().isInterrupted()) {
                    try {
                        if (service == null) {
                            var registry = LocateRegistry.getRegistry(host, port, new RmiSockets());
                            service = (AlertService) registry.lookup(AlertService.BINDING);
                        }
                        service.publish(alert.id().toString(), alert.time().toEpochMilli(),
                                alert.sender(), alert.text(), alert.words());
                        log.accept("Publicado no MOM · " + alert.sender() + " · " + alert.words());
                        break;
                    } catch (RemoteException | NotBoundException error) {
                        service = null;
                        if (!reportedFailure) {
                            log.accept("MOM indisponível. Nova tentativa em 2 s: " + alert.id());
                            reportedFailure = true;
                        }
                        Thread.sleep(2000);
                    }
                }
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    @Override public void close() {
        worker.interrupt();
    }
}
