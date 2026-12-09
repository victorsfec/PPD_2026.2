package br.com.victorsfec.projetofinal.shared;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Dados de um alerta, compartilhados em memória. O RMI usa campos simples. */
public record Alert(UUID id, Instant time, String sender, String text, List<String> matches) {
    public Alert {
        if (id == null || time == null) throw new IllegalArgumentException("Identificador e horário são obrigatórios.");
        sender = ChatProtocol.name(sender);
        text = ChatProtocol.message(text);
        matches = List.copyOf(matches);
        if (matches.isEmpty() || !SuspiciousWords.find(text, Set.copyOf(matches)).equals(matches)) {
            throw new IllegalArgumentException("Palavras sinalizadas incompatíveis com o texto.");
        }
    }

    public String words() {
        return String.join(", ", matches);
    }

    public static Alert fromFields(String id, long time, String sender, String text, String words) {
        if (words == null || words.length() > SuspiciousWords.MAX_WORDS * 66) {
            throw new IllegalArgumentException("Lista de palavras inválida.");
        }
        return new Alert(UUID.fromString(id), Instant.ofEpochMilli(time), sender, text, SuspiciousWords.parse(words));
    }
}
