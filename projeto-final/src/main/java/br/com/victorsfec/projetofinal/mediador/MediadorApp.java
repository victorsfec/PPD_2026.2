package br.com.victorsfec.projetofinal.mediador;

import br.com.victorsfec.projetofinal.mom.AlertTopic;
import br.com.victorsfec.projetofinal.shared.Alert;
import br.com.victorsfec.projetofinal.ui.Ui;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.lang.reflect.InvocationTargetException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

public final class MediadorApp {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private final JTextField url = new JTextField(AlertTopic.URL, 19);
    private final JTextField clientId = new JTextField(AlertTopic.MEDIADOR, 16);
    private final JLabel status = new JLabel("Assinatura desconectada");
    private final JLabel total = new JLabel("0 alertas recebidos");
    private final JButton toggle = Ui.button("Assinar tópico", true);
    private final JTextArea detail = Ui.text();
    private final AlertTable model = new AlertTable();
    private final JTable table = new JTable(model);
    private AtomicBoolean stop;
    private long received;

    JPanel panel() {
        JPanel config = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        config.setBackground(Color.WHITE);
        config.add(Ui.label("Broker", url));
        config.add(url);
        config.add(Ui.label("ID JMS", clientId));
        config.add(clientId);
        config.add(toggle);

        var plainText = new DefaultTableCellRenderer();
        plainText.putClientProperty("html.disable", true);
        table.setDefaultRenderer(Object.class, plainText);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(27);
        table.setGridColor(Ui.LINE);
        table.setSelectionBackground(new Color(214, 234, 233));
        table.setSelectionForeground(Ui.INK);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(65);
        table.getColumnModel().getColumn(1).setPreferredWidth(100);
        table.getColumnModel().getColumn(2).setPreferredWidth(150);
        table.getColumnModel().getColumn(3).setPreferredWidth(250);
        table.getSelectionModel().addListSelectionListener(event -> {
            int row = table.getSelectedRow();
            if (!event.getValueIsAdjusting()) showDetail(row < 0 ? null : model.rows.get(table.convertRowIndexToModel(row)));
        });
        showDetail(null);

        JPanel alerts = Ui.surface();
        JScrollPane scroll = Ui.scroll(table);
        scroll.setColumnHeaderView(table.getTableHeader());
        JScrollPane detailScroll = Ui.scroll(detail);
        detailScroll.setMinimumSize(new java.awt.Dimension(40, 108));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, scroll, detailScroll);
        split.setBorder(null);
        split.setResizeWeight(0.63);
        alerts.add(split, BorderLayout.CENTER);
        total.setForeground(Ui.MUTED);
        alerts.add(total, BorderLayout.SOUTH);

        JPanel body = Ui.surface();
        body.add(Ui.card("Assinatura do ActiveMQ", config), BorderLayout.NORTH);
        body.add(Ui.card("Alertas do chat", alerts), BorderLayout.CENTER);
        toggle.addActionListener(event -> toggleSubscription());
        return Ui.page("Mediador", "Tópico " + AlertTopic.TOPIC, body, status, 850, 590);
    }

    private void toggleSubscription() {
        if (stop != null) {
            stop.set(true);
            toggle.setEnabled(false);
            Ui.status(status, "Encerrando assinatura…", Ui.MUTED);
            return;
        }
        String address = url.getText().strip();
        String identity = clientId.getText().strip();
        AtomicBoolean closing = new AtomicBoolean();
        stop = closing;
        toggle.setEnabled(false);
        url.setEnabled(false);
        clientId.setEnabled(false);
        Ui.status(status, "Conectando ao tópico…", Ui.MUTED);
        Thread.startVirtualThread(() -> subscribe(address, identity, closing));
    }

    private void subscribe(String address, String identity, AtomicBoolean closing) {
        String failure = null;
        try (AlertSubscriber subscriber = new AlertSubscriber(address, identity)) {
            SwingUtilities.invokeLater(() -> {
                toggle.setText("Desconectar");
                toggle.setEnabled(true);
                Ui.status(status, "Assinatura ativa · " + identity, Ui.ACCENT);
            });
            while (!closing.get()) {
                subscriber.receive(400, alert -> {
                    try { SwingUtilities.invokeAndWait(() -> addAlert(alert)); }
                    catch (InterruptedException error) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(error);
                    } catch (InvocationTargetException error) {
                        throw new IllegalStateException(error.getCause());
                    }
                }, warning -> SwingUtilities.invokeLater(() -> Ui.status(status, warning, Ui.ERROR)));
            }
        } catch (Exception error) {
            failure = "Falha na assinatura · " + Ui.error(error);
        }
        String result = failure;
        SwingUtilities.invokeLater(() -> {
            stop = null;
            toggle.setText("Assinar tópico");
            toggle.setEnabled(true);
            url.setEnabled(true);
            clientId.setEnabled(true);
            Ui.status(status, result == null ? "Assinatura desconectada" : result, result == null ? Ui.MUTED : Ui.ERROR);
        });
    }

    private void addAlert(Alert alert) {
        if (!model.add(alert)) return;
        received++;
        total.setText(received == 1 ? "1 alerta recebido" : received + " alertas recebidos");
        if (table.getSelectedRow() < 0) table.scrollRectToVisible(table.getCellRect(table.getRowCount() - 1, 0, true));
    }

    private void showDetail(Alert alert) {
        if (alert == null) {
            detail.setText("Selecione um alerta para ler a mensagem completa.");
        } else {
            detail.setText(DATE.format(alert.time()) + " · " + alert.sender()
                    + "\nPalavras: " + alert.words() + "\n\n" + alert.text());
        }
        detail.setCaretPosition(0);
    }

    private static final class AlertTable extends AbstractTableModel {
        private static final String[] COLUMNS = {"Horário", "Usuário", "Palavras", "Mensagem"};
        private final List<Alert> rows = new ArrayList<>();

        boolean add(Alert alert) {
            if (rows.stream().anyMatch(previous -> previous.id().equals(alert.id()))) return false;
            if (rows.size() == 500) {
                rows.removeFirst();
                fireTableRowsDeleted(0, 0);
            }
            rows.add(alert);
            int row = rows.size() - 1;
            fireTableRowsInserted(row, row);
            return true;
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column]; }

        @Override public Object getValueAt(int row, int column) {
            Alert alert = rows.get(row);
            return switch (column) {
                case 0 -> Ui.time(alert.time());
                case 1 -> alert.sender();
                case 2 -> alert.words();
                case 3 -> alert.text();
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            Ui.launch(() -> Ui.show("Projeto Final | Mediador", new MediadorApp().panel(), 790, 425));
            return;
        }
        if (args.length < 2 || args.length > 3 || !args[0].equals("--console")) {
            System.out.println("Uso: java -jar projeto-final-1.0-mediador.jar --console <url-jms> [id-jms]");
            return;
        }
        String identity = args.length == 3 ? args[2] : AlertTopic.MEDIADOR;
        try (AlertSubscriber subscriber = new AlertSubscriber(args[1], identity)) {
            System.out.println("Assinatura ativa · " + identity + " · " + AlertTopic.TOPIC);
            while (true) {
                subscriber.receive(1000, alert -> System.out.printf("%s · %s · %s · %s · %s%n", DATE.format(alert.time()),
                        alert.sender(), alert.words(), alert.text(), alert.id()), System.err::println);
            }
        }
    }
}
