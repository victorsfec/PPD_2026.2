# Monitoramento de mensagens de um chat

Projeto final de Programação Paralela e Distribuída, IFCE 2026.2. Implementação com **Java 25, Swing, sockets TCP, Java RMI e Jakarta JMS com Apache ActiveMQ Classic**.

Os clientes trocam mensagens pelo Espião. Ele encaminha cada mensagem aos participantes, incluindo o autor, e verifica as palavras configuradas em sua interface. Ao encontrar uma correspondência, envia um único alerta por RMI ao serviço instalado na máquina do MOM. O serviço publica no tópico e o Mediador apresenta o aviso em sua própria janela.

## Executar os JARs

Use **JDK 25**. Extraia o pacote completo e abra os terminais na pasta `projeto-final`. Mantenha `lib/` ao lado de `target/`.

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

5. Envie `Olá, tudo bem?` e `URGENTE: precisamos planejar a ação.`. As duas mensagens aparecem nos dois chats. A segunda gera um alerta com as palavras `urgente, ação`. Selecione a linha no Mediador para ver a mensagem completa.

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

## Demonstração pelo console

O Espião e o Mediador também podem ser operados por terminal.

```powershell
java -jar target/projeto-final-1.0-espiao.jar --console 5050 127.0.0.1 1099 'urgente,sigilo,ação'
java -jar target/projeto-final-1.0-mediador.jar --console tcp://127.0.0.1:61616 mediador-console
```

Cada Mediador ativo precisa de um ID JMS próprio. Para receber alertas acumulados de uma assinatura, reconecte com seu ID original. A assinatura durável começa na primeira conexão bem-sucedida e guarda os alertas seguintes até a confirmação. Após um alerta ser exibido e confirmado, o broker pode removê-lo dessa assinatura.

A [explicação do código](docs/EXPLICACAO.md) detalha os protocolos, a concorrência e um roteiro de apresentação.

