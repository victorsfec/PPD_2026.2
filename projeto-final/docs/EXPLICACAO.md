# Explicação do código

## Componentes e fluxo

```text
Cliente Ana         Cliente Beto
     │ TCP               │ TCP
     └──────── Espião ────┘             Máquina A
                  │
                  │ chamada Java RMI
                  ▼
             MomGateway ─── JMS ──► ActiveMQ / KahaDB    Máquina B
                                      │ tópico
                                      ▼
                                   Mediador
```

1. Ana conecta um socket ao Espião. A conexão transporta primeiro o nome e recebe `OK` ou uma mensagem de rejeição. Depois do `OK`, cada quadro do cliente é uma mensagem textual e cada quadro do servidor é uma linha de conversa ou um aviso de presença. Os quadros usam `DataOutputStream.writeUTF` e `DataInputStream.readUTF`, que prefixam o conteúdo com seu tamanho em bytes.
2. `EspiaoServer` recebe a mensagem, valida seu tamanho e a coloca nas filas de saída dos participantes. O texto distribuído inclui o nome associado à conexão. O remetente vê a cópia que passou pelo servidor. Nomes ativos são únicos, sem distinção de maiúsculas e minúsculas.
3. O Espião compara a mensagem com o conjunto de palavras em vigor. `SuspiciousWords` segue a convenção do Projeto 3. Letras, marcas Unicode, números e `_` formam tokens. A comparação ignora caixa, normaliza Unicode para NFC e preserva acentos. `AÇÃO` corresponde a `ação`, enquanto `acao` e `superação` ficam fora dessa correspondência. A lista aceita até 100 palavras de até 64 caracteres, separadas por vírgula, ponto e vírgula ou quebra de linha. Uma lista vazia suspende a geração de alertas até a próxima alteração.
4. Uma correspondência gera um `Alert` contendo UUID, instante, autor, texto original e palavras encontradas em ordem de ocorrência. Várias ocorrências ou várias palavras geram um único alerta por mensagem. `AlertDispatcher` retira os alertas da fila e obtém o stub `AlertasProjetoFinal` no registro RMI da máquina do MOM. A chamada `AlertService.publish` leva os cinco campos ao gateway.
5. `MomGateway` recebe a chamada, valida os campos e publica um `MapMessage` persistente no tópico `ppd.projeto-final.alertas` por JMS. A publicação é síncrona e a chamada RMI só retorna depois de `send`. O ActiveMQ grava no KahaDB os alertas pendentes das assinaturas duráveis.
6. `AlertSubscriber` cria uma assinatura durável e recebe do tópico por JMS/TCP. `MediadorApp` insere o alerta na tabela Swing e o subscriber confirma o recebimento com `commit()`. A interface mostra horário, autor, palavras e mensagem. A seleção mostra o conteúdo completo.

## Onde encontrar a implementação

| Classe | Responsabilidade |
|---|---|
| `chat.ChatApp` e `chat.ChatConnection` | Interface, leitura e escrita do cliente TCP |
| `shared.ChatProtocol` | Limites de 24 caracteres no nome e 1.000 na mensagem, ambos em uma linha |
| `espiao.EspiaoApp` e `espiao.EspiaoServer` | Configuração das palavras, conexões e encaminhamento |
| `shared.SuspiciousWords` e `shared.Alert` | Detecção de palavras inteiras e dados de alerta |
| `espiao.AlertDispatcher` | Fila interna e envio RMI em outra thread |
| `shared.AlertService` e `shared.RmiSockets` | Contrato remoto e timeouts de transporte |
| `mom.MomGateway` | Registro RMI, implementação remota, produtor JMS e inicialização do ActiveMQ |
| `mom.AlertTopic` | Nome do tópico, contrato da mensagem e conexão JMS |
| `mediador.AlertSubscriber` e `mediador.MediadorApp` | Assinatura durável, confirmação e interface |
| `AppTest` | Cenários de integração com os três transportes reais |

## Concorrência e falhas

O Espião aceita até 32 conexões. Cada cliente tem um leitor e um escritor em threads virtuais e uma fila de saída de até 128 quadros. O servidor serializa o encaminhamento e a troca das regras pelo mesmo monitor, de modo que os clientes conectados vejam a mesma ordem da conversa. Um socket com a fila cheia é desconectado para manter a sala disponível.

O Espião publica a partir de uma thread separada. Se o destino RMI estiver indisponível, o chat continua e o Espião tenta reenviar o alerta atual a cada dois segundos após a falha. A fila mantém até 256 alertas em espera e o painel registra quando o limite provoca um descarte. Essa fila fica em memória do Espião e termina junto com o processo. O gateway serializa chamadas concorrentes para respeitar o uso da sessão JMS.

A interface Swing é atualizada na EDT. As conexões, leituras e publicações acontecem fora dela. O Mediador pode desconectar e assinar novamente com o mesmo ID durável. O broker entrega alertas ainda pendentes dessa assinatura, inclusive após reiniciar com a mesma pasta de dados. Caso a resposta RMI se perca após a publicação, uma nova tentativa pode gerar uma cópia com o mesmo UUID. A janela do Mediador suprime UUIDs repetidos entre os 500 alertas recentes que mantém em memória.

O sistema foi configurado para uma rede confiável de aula. Sockets TCP, RMI e JMS usam os protocolos acima sem autenticação ou TLS. O chat mantém seu histórico recente em memória. O disco do MOM guarda os alertas pendentes das assinaturas já registradas. O limite definido para o armazenamento persistente do broker é de 512 MiB. Em laboratório, use mensagens de demonstração.

## Roteiro da apresentação

1. Mostre o MOM na outra máquina e conecte primeiro o Mediador. Explique qual endereço e porta correspondem a cada transporte.
2. Conecte Ana e Beto. Envie `Olá` e confira os dois chats. Envie `URGENTE: verificar o sigilo.` e confira a mesma conversa e um alerta no Mediador.
3. No Espião, substitua a lista por `revisão` e clique em **Aplicar palavras**. Envie `Urgente` e depois `A revisão ficou pronta.`. Só a segunda mensagem dessa rodada gera alerta.
4. Desconecte o Mediador e envie outra mensagem com `revisão`. Aguarde **Publicado no MOM** no Espião. Reconecte o Mediador com seu ID original e confira a entrega pendente.
5. No código, percorra `EspiaoServer.relay`, `AlertDispatcher.dispatch`, `MomGateway.publish` e `AlertSubscriber.receive`. Esses métodos ligam detecção, chamada remota, publicação e confirmação.

