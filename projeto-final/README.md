# Monitoramento de mensagens de um chat

Projeto final de Programação Paralela e Distribuída, IFCE 2026.2. Implementação com **Java 25, Swing, sockets TCP, Java RMI e Jakarta JMS com Apache ActiveMQ Classic**.

Os clientes trocam mensagens pelo Espião. Ele encaminha cada mensagem aos participantes, incluindo o autor, e verifica as palavras configuradas em sua interface. Ao encontrar uma correspondência, envia um único alerta por RMI ao serviço instalado na máquina do MOM. O serviço publica no tópico e o Mediador apresenta o aviso em sua própria janela.

O projeto reúne os três mecanismos estudados na disciplina. Como no Fanorona com sockets, os clientes enviam suas ações a um servidor que distribui o resultado. A chamada do Espião ao MOM retoma o uso de uma interface remota do Fanorona com RMI. Já o tópico do ActiveMQ retoma a publicação e a assinatura do projeto de contagem de palavras. Aqui a assinatura é durável, o que permite ao Mediador recuperar alertas publicados durante uma desconexão.

## Executar os JARs

Use **JDK 25**. Na cópia do GitHub ou no ZIP extraído, abra os terminais na pasta `projeto-final`. Mantenha `lib/` ao lado de `target/`, pois os executáveis procuram as bibliotecas nesse caminho.

O primeiro executável é o JAR do MOM, que inicia o broker e o serviço RMI. Mediador, Espião e Chat são iniciados em processos separados.

1. Inicie o MOM e mantenha o terminal aberto.

   ```powershell
   java -jar target/projeto-final-1.0-mom.jar
   ```

2. Abra o Mediador. Mantenha `tcp://127.0.0.1:61616` e o ID `mediador-projeto-final`. Clique em **Assinar tópico**.

   ```powershell
   java -jar target/projeto-final-1.0-mediador.jar
   ```

3. Abra o Espião. Informe `urgente, sigilo, ação` em **Palavras suspeitas** e clique em **Iniciar servidor**. Para editar a lista com o servidor ativo, use **Aplicar palavras**.

   ```powershell
   java -jar target/projeto-final-1.0-espiao.jar
   ```

4. Execute o comando do chat em **dois** terminais. Conecte `Ana` e `Beto` usando `127.0.0.1` e a porta `5050`.

   ```powershell
   java -jar target/projeto-final-1.0-chat.jar
   ```

5. No chat de Ana, envie `Olá, tudo bem?`. No de Beto, envie `URGENTE: precisamos planejar a ação.`. Confira que as duas mensagens aparecem nas duas janelas de chat. No Mediador, a segunda gera uma linha com o usuário Beto e as palavras `urgente, ação`. Selecione essa linha para ler a mensagem completa.

## Como a mensagem de Beto chega ao Mediador

```mermaid
flowchart LR
    B["Chat de Beto"] -->|"texto por TCP"| E["Espião"]
    E -->|"conversa por TCP"| A["Chat de Ana"]
    E -->|"conversa por TCP"| B
    E -->|"alerta por RMI"| G["MomGateway"]
    G -->|"publicação JMS"| T["Tópico do ActiveMQ"]
    T -->|"assinatura JMS"| M["Mediador"]
```

1. **Beto entra na sala.** O cliente abre um socket com o Espião e envia seu nome. O servidor verifica se ele está disponível e responde `OK`. A partir daí, cada mensagem enviada nesse socket pertence a Beto. O protocolo usa `writeUTF` e `readUTF` para que o receptor consiga ler uma mensagem inteira do fluxo TCP.
2. **Os dois chats recebem a conversa.** Quando Beto envia a frase do exemplo, `EspiaoServer.relay` acrescenta o nome associado à conexão e coloca `Beto · URGENTE: precisamos planejar a ação.` na fila de saída de cada participante. Até a janela de Beto exibe a cópia que passou pelo servidor.
3. **O Espião identifica as palavras.** O filtro compara palavras inteiras, ignora diferenças entre maiúsculas e minúsculas e preserva acentos. Nessa frase, encontra `urgente` e `ação`. O Espião cria um único alerta com as duas ocorrências distintas e o entrega à fila de envio RMI. A saudação de Ana percorreu as mesmas conexões TCP e terminou na etapa de conversa.
4. **O alerta atravessa o RMI.** O `AlertDispatcher` localiza o serviço `AlertasProjetoFinal` no registro da máquina do MOM. Pela referência remota, chama `publish(id, time, sender, message, words)`. Na outra máquina, `MomGateway` valida os argumentos, monta uma mensagem JMS do tipo `MapMessage` e a publica no tópico `ppd.projeto-final.alertas`.
5. **O Mediador confirma o recebimento.** O retorno normal de `publish` indica que o broker aceitou o envio. A exibição acontece em outro momento. O Mediador recebe a publicação pela assinatura `alertas-do-chat`, atualiza a tabela na thread gráfica do Swing e só então chama `session.commit()` para confirmar o consumo.

### O que atravessa cada conexão

| Conexão | Dados do exemplo | Quem usa os dados |
|---|---|---|
| Chat → Espião, por TCP | Primeiro o nome `Beto`. Depois, um quadro com o texto da mensagem. | O Espião identifica o autor pelo socket, distribui a conversa e aplica o filtro. |
| Espião → serviço do MOM, por RMI | UUID do alerta, instante da detecção em milissegundos desde a época Unix, autor `Beto`, frase original e texto `urgente, ação`. | O serviço reconstrói o alerta e prepara a publicação. |
| ActiveMQ → Mediador, por JMS | A `MapMessage` leva os campos `id`, `time`, `sender`, `text` e `words`. O UUID é o mesmo que o Espião gerou. | A tabela apresenta horário, usuário, palavras e mensagem. O UUID permite reconhecer uma entrega repetida. |

## Onde encontrar cada parte do código

Para seguir uma mensagem no depurador, abra os métodos nesta ordem. Os links apontam para o código usado nos quatro executáveis.

| Etapa | Classe e método | O que observar |
|---|---|---|
| Envio do chat | [ChatConnection.send](src/main/java/br/com/victorsfec/projetofinal/chat/ChatConnection.java) | Escreve o texto no socket aberto quando o usuário entrou na sala. |
| Encaminhamento | [EspiaoServer.relay](src/main/java/br/com/victorsfec/projetofinal/espiao/EspiaoServer.java) | Enfileira a conversa para os clientes e consulta as regras vigentes. |
| Detecção | [SuspiciousWords.find](src/main/java/br/com/victorsfec/projetofinal/shared/SuspiciousWords.java) | Percorre as palavras do texto e reúne as correspondências em ordem de ocorrência. |
| Chamada remota | [AlertDispatcher.dispatch](src/main/java/br/com/victorsfec/projetofinal/espiao/AlertDispatcher.java) | Retira o alerta da fila local e chama o método definido em [AlertService](src/main/java/br/com/victorsfec/projetofinal/shared/AlertService.java). |
| Publicação | [MomGateway.publish](src/main/java/br/com/victorsfec/projetofinal/mom/MomGateway.java) | Valida os campos e usa [AlertTopic.encode](src/main/java/br/com/victorsfec/projetofinal/mom/AlertTopic.java) para produzir a mensagem JMS. |
| Recebimento | [AlertSubscriber.receive](src/main/java/br/com/victorsfec/projetofinal/mediador/AlertSubscriber.java) | Decodifica a mensagem, entrega o alerta à interface e confirma a transação. |

## Concorrência, falhas e limites

- **Duas pessoas enviam ao mesmo tempo.** O Espião executa o encaminhamento sob o mesmo bloqueio usado para alterar as palavras monitoradas. Assim, os participantes recebem as conversas na mesma ordem e cada mensagem é avaliada com uma lista de regras definida. A escrita em cada socket ocorre em uma thread virtual própria. O servidor admite até 32 conexões e fecha a conexão de um cliente se a fila individual de 128 quadros lotar.
- **A lista muda durante a conversa.** Com `urgente` configurada, `URGENTE!` gera alerta e `superurgente` passa pelo chat como palavra diferente. Se o operador trocar a lista por `sigilo` e clicar em **Aplicar palavras**, a próxima mensagem já usa a regra nova. Uma lista vazia suspende a geração de alertas. A configuração aceita até 100 palavras de até 64 caracteres cada.
- **O serviço RMI fica indisponível.** Uma thread separada tenta reenviar o alerta atual a cada dois segundos enquanto o chat continua distribuindo mensagens. A fila do Espião mantém até 256 alertas em espera, em memória. Quando ela enche, o Espião registra o descarte do novo alerta. Se o processo do Espião for encerrado, perde os envios ainda pendentes nessa fila.
- **O Mediador fica desconectado.** Para uma assinatura durável já criada, o ActiveMQ guarda os alertas pendentes em disco usando KahaDB. Para observar isso, desconecte o Mediador, envie outra mensagem com uma palavra monitorada e aguarde o registro **Publicado no MOM** no Espião. Ao reconectar o Mediador com o mesmo ID JMS, o alerta aparece. Se o broker reiniciar, a recuperação depende de usar o mesmo diretório de dados.
- **Uma publicação se repete.** Se o broker aceitar a publicação e a resposta RMI se perder, o Espião poderá tentar de novo com o mesmo UUID. A tabela verifica esse identificador antes de inserir a linha e suprime repetições entre os 500 alertas que mantém em memória.

## Demonstração em máquinas diferentes

Coloque o **MOM na máquina B** e o **Espião na máquina A**. O Mediador e os clientes podem ser executados em A ou em outros computadores da rede. Substitua os endereços de exemplo pelos endereços IPv4 reais.

| Máquina e processo | Configuração |
|---|---|
| B, MOM em `192.168.1.20` | `java -jar target/projeto-final-1.0-mom.jar 192.168.1.20` |
| A, Espião em `192.168.1.10` | Host do MOM `192.168.1.20`, porta RMI `1099` e porta do chat `5050` |
| Mediador | Broker `tcp://192.168.1.20:61616` |
| Chat de cada usuário | Espião `192.168.1.10`, porta `5050` |

Permita as conexões de entrada nas portas TCP **1099** (RMI) e **61616** (JMS) da máquina B, e **5050** (chat) da máquina A. O endereço no comando do MOM é o que o stub RMI anuncia aos clientes. O registro e o objeto remoto compartilham a porta RMI.

As opções posicionais do MOM são `[host-anunciado] [porta-rmi] [porta-jms] [diretorio-dados]`. Por padrão, o ActiveMQ usa a pasta `dados-mom/` para armazenar o estado e as mensagens persistentes.

## Compilar e testar

No PowerShell, na pasta `projeto-final`:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

O script verifica o chat TCP, RMI e pub/sub JMS e gera os quatro JARs. Se o JDK 25 estiver fora do PATH, passe `-JdkHome`. O script usa as bibliotecas da entrega, consulta `../mom/lib` se faltar alguma e recorre ao Maven Central para os arquivos ainda ausentes.

Com JDK 25 e Maven, também é possível compilar com `mvn package`. O `pom.xml` permite importar o módulo no VS Code ou em outra IDE como projeto Maven.

### O que os testes verificam

A suíte [AppTest](src/test/java/br/com/victorsfec/projetofinal/AppTest.java) faz **35 verificações** usando sockets TCP locais, chamadas RMI e um broker ActiveMQ com armazenamento temporário de teste. Ao concluir, imprime `OK: 35 verificações do Projeto Final.`

| Cenário | Resultado conferido |
|---|---|
| Ana e Beto entram e conversam | O servidor rejeita o nome duplicado `ana`. Cada mensagem válida chega a ambos, inclusive ao autor. |
| Uma palavra se repete na mesma frase | `URGENTE! Planejar a ação. Urgente!` gera um alerta de Beto com `urgente, ação`. Dois assinantes independentes recebem o mesmo alerta. |
| O operador muda as regras | Ao trocar a lista por `sigilo`, uma nova mensagem contendo apenas a regra anterior passa pelo chat. A mensagem `SIGILO agora.` gera um alerta. |
| O Mediador sai e o MOM reinicia | O teste preserva o diretório de dados, reabre a assinatura e verifica tanto o alerta pendente no broker quanto o alerta que o Espião reteve durante a queda do MOM. |

Esses testes usam a mesma máquina. A seção **Demonstração em máquinas diferentes** descreve os endereços e as portas para repetir o percurso na rede da apresentação.

## Demonstração pelo console

O Espião e o Mediador também podem ser operados por terminal.

```powershell
java -jar target/projeto-final-1.0-espiao.jar --console 5050 127.0.0.1 1099 'urgente,sigilo,ação'
java -jar target/projeto-final-1.0-mediador.jar --console tcp://127.0.0.1:61616 mediador-console
```

Cada Mediador ativo precisa de um ID JMS próprio. Para receber alertas acumulados de uma assinatura, reconecte com seu ID original. A assinatura durável começa na primeira conexão bem-sucedida e guarda os alertas seguintes até a confirmação. Após um alerta ser exibido e confirmado, o broker pode removê-lo dessa assinatura.

A [explicação do código](docs/EXPLICACAO.md) detalha os protocolos, a concorrência e um roteiro de apresentação.

