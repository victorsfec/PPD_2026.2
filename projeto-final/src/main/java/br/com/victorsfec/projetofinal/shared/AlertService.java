package br.com.victorsfec.projetofinal.shared;

import java.rmi.Remote;
import java.rmi.RemoteException;

public interface AlertService extends Remote {
    int PORT = 1099;
    String BINDING = "AlertasProjetoFinal";

    void publish(String id, long time, String sender, String message, String words) throws RemoteException;
}
