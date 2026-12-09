package br.com.victorsfec.projetofinal.shared;

import java.io.IOException;
import java.io.Serializable;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.rmi.server.RMIClientSocketFactory;

/** Limita a espera tanto do lookup quanto de uma chamada ao objeto remoto. */
public record RmiSockets() implements RMIClientSocketFactory, Serializable {
    @java.io.Serial
    private static final long serialVersionUID = 1L;

    @Override public Socket createSocket(String host, int port) throws IOException {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), 2500);
            socket.setSoTimeout(7000);
            return socket;
        } catch (IOException error) {
            socket.close();
            throw error;
        }
    }
}
