package br.com.victorsfec.projetofinal.shared;

/** Regras dos campos enviados pelos sockets TCP. Cada quadro usa writeUTF/readUTF. */
public final class ChatProtocol {
    public static final int PORT = 5050;
    public static final String ACCEPTED = "OK";
    public static final int MAX_NAME = 24;
    public static final int MAX_MESSAGE = 1000;

    private ChatProtocol() { }

    public static String name(String value) {
        return field(value, MAX_NAME, "Nome");
    }

    public static String message(String value) {
        return field(value, MAX_MESSAGE, "Mensagem");
    }

    private static String field(String value, int limit, String label) {
        if (value == null) throw new IllegalArgumentException(label + " obrigatório.");
        String text = value.strip();
        if (text.isEmpty() || text.length() > limit || text.codePoints().anyMatch(c ->
                Character.isISOControl(c) || c == '\u2028' || c == '\u2029')) {
            throw new IllegalArgumentException(label + " deve ter de 1 a " + limit + " caracteres em uma linha.");
        }
        return text;
    }
}
