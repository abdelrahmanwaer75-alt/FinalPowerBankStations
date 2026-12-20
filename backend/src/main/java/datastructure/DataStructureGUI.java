package datastructure;

import datastructure.bst.PowerBankBST;
import datastructure.linkedlist.ActiveRentalList;
import datastructure.linkedlist.RentalHistoryList;
import datastructure.linkedlist.StatusHistoryList;
import datastructure.models.PowerBank;
import datastructure.models.RentalRecord;
import datastructure.models.Reservation;
import datastructure.models.Station;
import datastructure.models.StatusHistory;
import datastructure.models.WaitingRequest;
import datastructure.hashtable.HashTable;
import datastructure.heap.Heap;
import datastructure.heap.PriorityHeap;
import datastructure.queue.GlobalWaitingQueue;
import datastructure.queue.LinkedQueue;
import datastructure.queue.ReservationQueue;
import datastructure.stack.ArrayStack;
import datastructure.sorting.Sorting;
import datastructure.services.PowerBankService;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.sql.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Consumer;

public final class DataStructureGUI {
    private static final String DEFAULT_DATABASE = "powerbank_data_structures";
    private final String jdbcUrl;
    private final String dbUser;
    private final String dbPassword;
    private final JLabel connectionState = new JLabel("Connecting to the Data Structures database...");
    private final JLabel summary = new JLabel("Loading data...");
    private final Map<String, JTable> tables = new LinkedHashMap<>();
    private final Map<String, DefaultTableModel> tableModels = new LinkedHashMap<>();
    private final Map<String, TableSpec> specs = new LinkedHashMap<>();
    private List<StationChoice> stationChoices = new ArrayList<>();
    private Map<Long,RentalPricing> activePricing = new HashMap<>();
    private Map<Long,Long> reservationDeadlines = new HashMap<>();
    private final JTextArea structuresArea = new JTextArea();
    private boolean expirationRefreshRequested;
    private boolean extensionsReady;
    private JFrame frame;

    // Creates a new DataStructureGUI.
    private DataStructureGUI() {
        String host = env("DS_DB_HOST", "localhost");
        String port = env("DS_DB_PORT", "3306");
        String schema = env("DS_DB_NAME", DEFAULT_DATABASE);
        if (!schema.matches("[A-Za-z0-9_]+")) throw new IllegalArgumentException("Invalid DS_DB_NAME");
        jdbcUrl = "jdbc:mysql://" + host + ":" + port + "/" + schema
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Africa/Cairo"
                + "&connectTimeout=8000&socketTimeout=30000&tcpKeepAlive=true";
        dbUser = env("DS_DB_USER", env("DB_USER", "root"));
        dbPassword = env("DS_DB_PASSWORD", env("DB_PASSWORD", ""));
        configureTables();
    }

    // Starts the application.
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new DataStructureGUI().show());
    }

    // Shows the window.
    private void show() {
        frame = new JFrame("PowerBank Stations — Data Structures Manager");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setMinimumSize(new Dimension(980, 650));
        frame.setSize(1200, 780);
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        JPanel header = new JPanel(new BorderLayout(8, 6));
        JLabel title = new JLabel("Data Structures Database Manager");
        title.setFont(title.getFont().deriveFont(22f));
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> refreshData());
        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.add(title, BorderLayout.WEST);
        titleRow.add(refresh, BorderLayout.EAST);
        header.add(titleRow, BorderLayout.NORTH);
        header.add(summary, BorderLayout.SOUTH);
        root.add(header, BorderLayout.NORTH);
        root.add(createTabs(), BorderLayout.CENTER);
        root.add(connectionState, BorderLayout.SOUTH);
        frame.setContentPane(root);
        frame.setVisible(true);
        new javax.swing.Timer(1000,e->refreshActiveRentalTicker()).start();
        refreshData();
    }

    // Configures the tables.
    private void configureTables() {
        specs.put("Stations", new TableSpec("stations",
                "SELECT s.id,s.name,s.total_capacity,COUNT(p.id) available,s.status "
                        + "FROM stations s LEFT JOIN powerbanks p ON p.station_id=s.id AND p.status='AVAILABLE' "
                        + "GROUP BY s.id,s.name,s.total_capacity,s.status ORDER BY s.id",
                new String[]{"ID", "Station", "Capacity", "Available", "Status"}, 0,
                new Field[]{Field.text("name", "Station name", 1), Field.number("total_capacity", "Capacity", 2),
                        Field.choice("status", "Status", 4, "ACTIVE", "INACTIVE")}));
        specs.put("PowerBanks (BST)", new TableSpec("powerbanks",
                "SELECT id,station_id,status FROM powerbanks ORDER BY id",
                new String[]{"ID", "Station ID", "Status"}, 0,
                new Field[]{Field.station("station_id", "Station", 1),
                        Field.choice("status", "Status", 2, "AVAILABLE", "RESERVED", "RENTED",
                                "RETURNED_PENDING_REVIEW", "UNDER_MAINTENANCE", "UNAVAILABLE", "RETIRED")}));
        specs.put("Reservations (Queue)", new TableSpec("reservations",
                "SELECT id,user_id,station_id,powerbank_id,created_at,expires_at,status FROM reservations "
                        + "WHERE status IN ('PENDING','CONFIRMED') ORDER BY created_at,id",
                new String[]{"ID", "Customer ID", "Station ID", "PowerBank ID", "Created", "Expires", "Time left", "Status"}, 0,
                new Field[]{Field.station("station_id", "Pickup station", 2)}));
        specs.put("Global Waiting Queue", new TableSpec("waiting_list",
                "SELECT id,user_id,station_id,created_at,status FROM waiting_list "
                        + "WHERE status IN ('WAITING','NOTIFIED') ORDER BY created_at,id",
                new String[]{"ID", "Queue Position", "Customer ID", "Preferred Station", "Created", "Status"}, 0,
                new Field[]{Field.station("station_id", "Preferred station", 3),
                        Field.choice("status", "Status", 5, "WAITING", "NOTIFIED", "CANCELLED", "FULFILLED")}));
        specs.put("Active Rentals (Linked List)", new TableSpec("rentals",
                "SELECT id,user_id,powerbank_id,pickup_station_id,start_time,status FROM rentals "
                        + "WHERE status='ACTIVE' ORDER BY start_time,id",
                new String[]{"ID", "Customer ID", "PowerBank ID", "Pickup Station", "Start Time", "Elapsed (min)", "Estimated cost (EGP)", "Status"}, 0,
                new Field[0]));
        specs.put("Rental History (Linked List)", new TableSpec("rentals",
                "SELECT id,user_id,powerbank_id,pickup_station_id,start_time,end_time,final_cost,status FROM rentals "
                        + "WHERE status<>'ACTIVE' ORDER BY start_time,id",
                new String[]{"ID", "Customer ID", "PowerBank ID", "Pickup Station", "Start Time", "End Time", "Final Cost", "Status"}, 0,
                new Field[0]));
        specs.put("Returns (Inspection Queue)", new TableSpec("ds_returns",
                "SELECT id,rental_id,powerbank_id,return_station_id,returned_at,duration_minutes,final_cost,status FROM ds_returns ORDER BY returned_at DESC,id DESC",
                new String[]{"Return ID", "Rental ID", "PowerBank ID", "Return Station", "Returned At", "Minutes", "Cost (EGP)", "Status"}, 0, new Field[0]));
        specs.put("Status History", new TableSpec("powerbank_status_history",
                "SELECT id,powerbank_id,old_status,new_status,changed_at FROM powerbank_status_history ORDER BY changed_at,id",
                new String[]{"Event ID", "PowerBank ID", "Old Status", "New Status", "Changed At"}, 0, new Field[0]));
        specs.put("Rental Pricing",new TableSpec("ds_settings",
                "SELECT id,base_fee,price_per_minute,free_minutes,daily_max_fee FROM ds_settings WHERE id=1",
                new String[]{"ID","Base fee (EGP)","Price per minute (EGP)","Free minutes","Daily cap (EGP)"},0,
                new Field[]{Field.decimal("base_fee","Base fee (EGP)",1,false),Field.decimal("price_per_minute","Price per minute (EGP)",2,false),
                        Field.number("free_minutes","Free minutes",3),Field.decimal("daily_max_fee","Daily cap (EGP, blank = no cap)",4,true)}));
    }

    private static final Map<String, String> TAB_LABELS = new LinkedHashMap<>();
    static {
        TAB_LABELS.put("Stations", "Stations");
        TAB_LABELS.put("PowerBanks (BST)", "PowerBanks");
        TAB_LABELS.put("Reservations (Queue)", "Reservations");
        TAB_LABELS.put("Global Waiting Queue", "Waiting");
        TAB_LABELS.put("Active Rentals (Linked List)", "Active");
        TAB_LABELS.put("Rental History (Linked List)", "History");
        TAB_LABELS.put("Returns (Inspection Queue)", "Returns");
        TAB_LABELS.put("Status History", "Status");
        TAB_LABELS.put("Rental Pricing", "Pricing");
    }

    // Returns the tab label.
    private static String tabLabel(String title) {
        return TAB_LABELS.getOrDefault(title, title);
    }

    // Creates the tabs.
    private JTabbedPane createTabs() {
        JTabbedPane tabs = new JTabbedPane();
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.setFont(tabs.getFont().deriveFont(12f));
        DefaultTableModel summaryModel = new DefaultTableModel(new String[]{"Item", "Count"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        JTable summaryTable = new JTable(summaryModel);
        summaryTable.setFillsViewportHeight(true);
        tables.put("Summary", summaryTable);
        tableModels.put("Summary", summaryModel);
        tabs.addTab("Summary", new JScrollPane(summaryTable));
        tabs.setToolTipTextAt(0, "Summary of the snapshot");
        tabs.addTab("Structures", createStructuresPanel());
        tabs.setToolTipTextAt(1, "Hash table, max-heap, stack, queue and the sorting comparison");
        for (Map.Entry<String, TableSpec> entry : specs.entrySet()) {
            String title = entry.getKey();
            TableSpec spec = entry.getValue();
            DefaultTableModel model = new DefaultTableModel(spec.headers, 0) {
                @Override public boolean isCellEditable(int row, int column) { return false; }
            };
            JTable table = new JTable(model);
            table.setAutoCreateRowSorter(true);
            table.setFillsViewportHeight(true);
            tables.put(title, table);
            tableModels.put(title, model);

            JPanel content = new JPanel(new BorderLayout(6, 6));
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
            if (title.equals("Reservations (Queue)")) {
                JButton add = new JButton("Reserve PowerBank");
                JButton start = new JButton("Start rental");
                JButton cancel = new JButton("Cancel reservation");
                add.addActionListener(e -> addRecord(title));
                start.addActionListener(e -> startSelectedReservation());
                cancel.addActionListener(e -> cancelSelectedReservation());
                actions.add(add); actions.add(start); actions.add(cancel);
            } else if (title.equals("Active Rentals (Linked List)")) {
                JButton ret = new JButton("Return selected PowerBank");
                ret.addActionListener(e -> returnSelectedRental());
                actions.add(ret);
            } else if (title.equals("PowerBanks (BST)")) {
                JButton add = new JButton("Add");
                JButton edit = new JButton("Edit selected");
                JButton retire = new JButton("Retire selected");
                add.addActionListener(e -> addRecord(title));
                edit.addActionListener(e -> editRecord(title));
                retire.addActionListener(e -> deleteRecord(title));
                actions.add(add); actions.add(edit); actions.add(retire);
            } else if (title.equals("Returns (Inspection Queue)")) {
                JButton approve = new JButton("Approve inspection");
                JButton reject = new JButton("Reject / mark unavailable");
                JButton review = new JButton("Flag for manual review");
                approve.addActionListener(e -> reviewSelectedReturn("APPROVED"));
                reject.addActionListener(e -> reviewSelectedReturn("REJECTED"));
                review.addActionListener(e -> reviewSelectedReturn("REQUIRES_MANUAL_REVIEW"));
                actions.add(approve); actions.add(reject); actions.add(review);
            } else if(title.equals("Rental Pricing")) {
                JButton edit=new JButton("Edit pricing");
                edit.addActionListener(e->editRecord(title));actions.add(edit);
            } else if (title.equals("Rental History (Linked List)")) {
                actions.add(new JLabel("Completed rentals are recorded when a return is confirmed."));
            } else if (spec.fields.length > 0) {
                JButton add = new JButton("Add");
                JButton edit = new JButton("Edit selected");
                JButton delete = new JButton("Delete selected");
                add.addActionListener(e -> addRecord(title));
                edit.addActionListener(e -> editRecord(title));
                delete.addActionListener(e -> deleteRecord(title));
                actions.add(add); actions.add(edit); actions.add(delete);
            } else {
                actions.add(new JLabel("Append-only audit log — editing and deletion are disabled."));
            }
            content.add(actions, BorderLayout.NORTH);
            content.add(new JScrollPane(table), BorderLayout.CENTER);
            tabs.addTab(tabLabel(title), content);
            tabs.setToolTipTextAt(tabs.getTabCount() - 1, title);
        }
        return tabs;
    }

    // A live view of the newer course structures: hash table, heap, stack, queue and the sorts.
    private JPanel createStructuresPanel() {
        structuresArea.setEditable(false);
        structuresArea.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
        structuresArea.setText("Load the database to fill this view.");
        JPanel content = new JPanel(new BorderLayout(6, 6));
        JButton rebuild = new JButton("Rebuild view");
        rebuild.addActionListener(e -> refreshData());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(rebuild);
        actions.add(new JLabel("Hash table, max-heap, stack, FIFO queue and six sorting algorithms, all hand written."));
        content.add(actions, BorderLayout.NORTH);
        content.add(new JScrollPane(structuresArea), BorderLayout.CENTER);
        return content;
    }

    // Recomputes the structures view from the snapshot that is already in memory.
    private void updateStructures(Snapshot s) {
        structuresArea.setText(StructuresReport.build(s.inventory, s.stations, s.statusHistory, s.waiting));
        structuresArea.setCaretPosition(0);
    }

    // Refreshes the data.
    private void refreshData() {
        setBusy(true);
        new SwingWorker<Snapshot, String>() {
            @Override protected Snapshot doInBackground() throws Exception {
                publish("Connecting to MySQL database " + env("DS_DB_NAME", DEFAULT_DATABASE) + "...");
                try (Connection connection = connect()) {
                    return readSnapshot(connection, message -> publish(message));
                }
            }
            @Override protected void process(List<String> messages) {
                if (!messages.isEmpty()) connectionState.setText(messages.get(messages.size() - 1));
            }
            @Override protected void done() {
                setBusy(false);
                try {
                    showSnapshot(get());
                    connectionState.setText("Connected to " + env("DS_DB_NAME", DEFAULT_DATABASE)
                            + " — changes are saved in MySQL.");
                } catch (Exception exception) {
                    Throwable cause = exception.getCause() == null ? exception : exception.getCause();
                    connectionState.setText("Database connection failed.");
                    showError(databaseError(cause));
                }
            }
        }.execute();
    }

    // Opens the database connection.
    private Connection connect() throws SQLException {
        Connection db=DriverManager.getConnection(jdbcUrl,dbUser,dbPassword);
        try { ensureDataStructureExtensions(db); return db; }
        catch(SQLException exception) { db.close(); throw exception; }
    }

    // Makes sure the data structure extensions exists.
    private synchronized void ensureDataStructureExtensions(Connection db)throws SQLException {
        if(extensionsReady) return;
        try(Statement statement=db.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS customers (id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY, display_name VARCHAR(120) NOT NULL DEFAULT 'GUI Customer', created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP) ENGINE=InnoDB");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS ds_settings (id TINYINT UNSIGNED NOT NULL PRIMARY KEY, base_fee DECIMAL(10,2) NOT NULL DEFAULT 0, price_per_minute DECIMAL(10,6) NOT NULL DEFAULT 0.133333, free_minutes INT UNSIGNED NOT NULL DEFAULT 5, daily_max_fee DECIMAL(10,2) NULL DEFAULT 40.00) ENGINE=InnoDB");
            statement.executeUpdate("INSERT IGNORE INTO ds_settings (id) VALUES (1)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS ds_returns (id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY, rental_id BIGINT UNSIGNED NOT NULL UNIQUE, powerbank_id BIGINT UNSIGNED NOT NULL, return_station_id BIGINT UNSIGNED NOT NULL, returned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, duration_minutes INT UNSIGNED NOT NULL, final_cost DECIMAL(10,2) NOT NULL, status ENUM('PENDING_REVIEW','APPROVED','REQUIRES_MANUAL_REVIEW') NOT NULL DEFAULT 'PENDING_REVIEW', notes VARCHAR(500) NULL, CONSTRAINT fk_ds_return_rental FOREIGN KEY (rental_id) REFERENCES rentals(id) ON DELETE RESTRICT, CONSTRAINT fk_ds_return_bank FOREIGN KEY (powerbank_id) REFERENCES powerbanks(id) ON DELETE RESTRICT, CONSTRAINT fk_ds_return_station FOREIGN KEY (return_station_id) REFERENCES stations(id) ON DELETE RESTRICT) ENGINE=InnoDB");
            statement.executeUpdate("ALTER TABLE ds_returns MODIFY status ENUM('PENDING_REVIEW','APPROVED','REQUIRES_MANUAL_REVIEW','REJECTED') NOT NULL DEFAULT 'PENDING_REVIEW'");
        }
        ensureColumn(db,"reservations","expires_at","TIMESTAMP NULL");
        ensureColumn(db,"rentals","duration_minutes","INT UNSIGNED NULL");
        ensureColumn(db,"rentals","reservation_id","BIGINT UNSIGNED NULL");
        ensureColumn(db,"rentals","pricing_base_fee","DECIMAL(10,2) NOT NULL DEFAULT 0");
        ensureColumn(db,"rentals","price_per_minute","DECIMAL(10,6) NOT NULL DEFAULT 0.133333");
        ensureColumn(db,"rentals","free_minutes","INT UNSIGNED NOT NULL DEFAULT 5");
        ensureColumn(db,"rentals","daily_max_fee","DECIMAL(10,2) NULL DEFAULT 40.00");
        try(Statement statement=db.createStatement()) {
            statement.executeUpdate("UPDATE reservations SET expires_at=DATE_ADD(created_at, INTERVAL 15 MINUTE) WHERE expires_at IS NULL");
            statement.executeUpdate("INSERT IGNORE INTO customers (id,display_name) SELECT ids.user_id,'Existing customer' FROM (SELECT user_id FROM reservations UNION SELECT user_id FROM waiting_list UNION SELECT user_id FROM rentals) ids");
        }
        extensionsReady=true;
    }

    // Makes sure the column exists.
    private static void ensureColumn(Connection db,String table,String column,String definition)throws SQLException {
        try(ResultSet columns=db.getMetaData().getColumns(db.getCatalog(),null,table,column)) {
            if(!columns.next()) try(Statement alter=db.createStatement()) {
                alter.executeUpdate("ALTER TABLE `"+table+"` ADD COLUMN `"+column+"` "+definition);
            }
        }
    }

    // Adds the record.
    private void addRecord(String title) {
        TableSpec spec = specs.get(title);
        Object[] values = showEditor(title, spec, null);
        if (values == null) return;
        if (isCustomerRecord(title)) {
            executeAddCustomerRecord(title, values);
            return;
        }
        if (title.equals("Stations")) {
            executeAddStation(values);
            return;
        }
        if(title.equals("PowerBanks (BST)")) {
            executeAddPowerBank(values);
            return;
        }
        String columns = Arrays.stream(spec.fields).map(field -> field.column).reduce((a, b) -> a + "," + b).orElse("");
        String marks = String.join(",", Collections.nCopies(spec.fields.length, "?"));
        String sql = "INSERT INTO " + spec.table + " (" + columns + ") VALUES (" + marks + ")";
        executeChange(title, sql, values);
    }

    // Updates the edit record.
    private void editRecord(String title) {
        TableSpec spec = specs.get(title);
        JTable table = tables.get(title);
        int selected = table.getSelectedRow();
        if (selected < 0) { showError("Select a row to edit."); return; }
        int modelRow = table.convertRowIndexToModel(selected);
        Object[] values = showEditor(title, spec, modelRow);
        if (values == null) return;
        if(title.equals("Stations")) {
            executeEditStation(tableModels.get(title).getValueAt(modelRow,spec.keyIndex),values);
            return;
        }
        if(title.equals("PowerBanks (BST)")) {
            executeEditPowerBank(tableModels.get(title).getValueAt(modelRow,spec.keyIndex),values);
            return;
        }
        String assignments = Arrays.stream(spec.fields).map(field -> field.column + "=?")
                .reduce((a, b) -> a + "," + b).orElse("");
        Object[] params = Arrays.copyOf(values, values.length + 1);
        params[values.length] = tableModels.get(title).getValueAt(modelRow, spec.keyIndex);
        executeChange(title, "UPDATE " + spec.table + " SET " + assignments + " WHERE id=?", params);
    }

    // Deletes the record.
    private void deleteRecord(String title) {
        TableSpec spec = specs.get(title);
        JTable table = tables.get(title);
        int selected = table.getSelectedRow();
        if (selected < 0) { showError("Select a row to delete."); return; }
        int modelRow = table.convertRowIndexToModel(selected);
        Object id = tableModels.get(title).getValueAt(modelRow, spec.keyIndex);
        String prompt=title.equals("PowerBanks (BST)")?"Retire PowerBank "+id+"? Its status history will be retained."
                :title.equals("Reservations (Queue)")?"Cancel reservation "+id+" and release its PowerBank?"
                :title.equals("Global Waiting Queue")?"Cancel waiting request "+id+"?":"Delete record "+id+"?";
        int confirm = JOptionPane.showConfirmDialog(frame, prompt,
                "Confirm action", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return;
        if (title.equals("PowerBanks (BST)")) {
            retirePowerBank(id);
            return;
        }
        if (title.equals("Reservations (Queue)")) {
            cancelReservation(id);
            return;
        }
        if (title.equals("Global Waiting Queue")) {
            runLifecycleAction("Waiting request",db->{
                try(PreparedStatement u=db.prepareStatement("UPDATE waiting_list SET status='CANCELLED' WHERE id=? AND status IN ('WAITING','NOTIFIED')")) {
                    u.setObject(1,id);if(u.executeUpdate()==0)throw new FriendlyOperationException("This request has already been fulfilled or cancelled.");
                }
                return "Waiting request cancelled.";
            });
            return;
        }
        // Runs the change.
        executeChange(title, "DELETE FROM " + spec.table + " WHERE id=?", new Object[]{id});
    }

    // Shows the editor.
    private Object[] showEditor(String title, TableSpec spec, Integer modelRow) {
        JPanel form = new JPanel(new java.awt.GridLayout(0, 2, 8, 8));
        Field[] fields = editorFields(title, spec, modelRow);
        JComponent[] editors = new JComponent[fields.length];
        DefaultTableModel model = modelRow == null ? null : tableModels.get(title);
        for (int i = 0; i < fields.length; i++) {
            Field field = fields[i];
            form.add(new JLabel(field.label));
            if (field.options != null) {
                String[] options;
                if (title.equals("Reservations (Queue)") && model == null)
                    options = new String[]{"PENDING", "CONFIRMED"};
                else if (title.equals("PowerBanks (BST)") && model == null && field.column.equals("status"))
                    options = new String[]{"AVAILABLE", "UNDER_MAINTENANCE", "UNAVAILABLE"};
                else options = field.options;
                JComboBox<String> combo = new JComboBox<>(options);
                if (title.equals("Active Rentals (Linked List)") && model == null && field.column.equals("status"))
                    combo.setEnabled(false);
                if (model != null) combo.setSelectedItem(String.valueOf(model.getValueAt(modelRow, field.displayIndex)));
                editors[i] = combo;
            } else if (field.stationReference) {
                JComboBox<StationChoice> combo = new JComboBox<>(stationChoices.toArray(StationChoice[]::new));
                if (model != null) {
                    Object stationId = model.getValueAt(modelRow, field.displayIndex);
                    for (int j = 0; j < combo.getItemCount(); j++) {
                        if (String.valueOf(combo.getItemAt(j).id).equals(String.valueOf(stationId))) combo.setSelectedIndex(j);
                    }
                }
                editors[i] = combo;
            } else {
                String initial = model == null && field.column.equals("start_time")
                        ? java.time.LocalDateTime.now().withNano(0).toString().replace('T',' ')
                        : (model == null ? field.defaultValue
                        : cellValue(model.getValueAt(modelRow, field.displayIndex)));
                JTextField text = new JTextField(initial, 22);
                editors[i] = text;
            }
            form.add(editors[i]);
        }
        int result = JOptionPane.showConfirmDialog(frame, form, modelRow == null ? "Add " + title : "Edit " + title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return null;
        Object[] values = new Object[fields.length];
        try {
            for (int i = 0; i < fields.length; i++) {
                Field field = fields[i];
                String value;
                if (editors[i] instanceof JComboBox<?> combo && field.stationReference) {
                    StationChoice station = (StationChoice) combo.getSelectedItem();
                    if (station == null) throw new IllegalArgumentException("Add a station first, then try again.");
                    values[i] = station.id;
                    continue;
                } else value = editors[i] instanceof JComboBox<?> combo
                        ? String.valueOf(combo.getSelectedItem()) : ((JTextField) editors[i]).getText().trim();
                if (value.isEmpty() && field.nullable) values[i] = null;
                else if (value.isEmpty()) throw new IllegalArgumentException(field.label + " is required.");
                else if (field.numeric) {
                    long number=Long.parseLong(value);
                    if(number<0)throw new IllegalArgumentException(field.label+" must be zero or greater.");
                    values[i]=number;
                }
                else if (field.decimal) {
                    double number=Double.parseDouble(value);
                    if(!Double.isFinite(number)||number<0)throw new IllegalArgumentException(field.label+" must be a finite, non-negative number.");
                    values[i]=number;
                }
                else values[i] = value;
            }
            return values;
        } catch (RuntimeException exception) {
            showError("Check the entered values. " + exception.getMessage());
            return null;
        }
    }

    // Returns the editor fields.
    private Field[] editorFields(String title, TableSpec spec, Integer modelRow) {
        if (modelRow != null) return spec.fields;
        if (title.equals("Stations")) {
            return new Field[]{spec.fields[0], spec.fields[1], spec.fields[2],
                    new Field("initial_available", "Initial available PowerBanks", -1,
                            true, false, false, null, "0", false)};
        }
        if (title.equals("PowerBanks (BST)")) {
            return new Field[]{spec.fields[0], spec.fields[1],
                    new Field("quantity", "Number of PowerBanks to add", -1,
                            true, false, false, null, "1", false)};
        }
        return spec.fields;
    }

    // Runs the change.
    private void executeChange(String title, String sql, Object[] params) {
        setBusy(true);
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                try (Connection connection = connect(); PreparedStatement statement = connection.prepareStatement(sql)) {
                    for (int i = 0; i < params.length; i++) statement.setObject(i + 1, params[i]);
                    statement.executeUpdate();
                }
                return null;
            }
            @Override protected void done() {
                setBusy(false);
                try { get(); connectionState.setText(title + " saved successfully."); refreshData(); }
                catch (Exception exception) {
                    Throwable cause = exception.getCause() == null ? exception : exception.getCause();
                    showError(friendlyError(title, cause));
                    connectionState.setText("Save failed. Correct the record and try again.");
                }
            }
        }.execute();
    }

    // Marks the window busy while a query runs.
    private void setBusy(boolean busy) {
        connectionState.setText(busy ? "Working with the database..." : connectionState.getText());
        for (JTable table : tables.values()) table.setEnabled(!busy);
    }

    // Reads the snapshot.
    private Snapshot readSnapshot(Connection db, Consumer<String> progress) throws SQLException {
        Snapshot s = new Snapshot();
        expireDueReservations(db);
        progress.accept("Loading stations..."); loadStations(db, s);
        progress.accept("Loading PowerBanks and building the BST..."); loadPowerBanks(db, s);
        progress.accept("Loading reservations..."); loadReservations(db, s);
        progress.accept("Loading the global waiting queue..."); loadWaiting(db, s);
        progress.accept("Loading active rentals and rental history..."); loadRentals(db, s);
        progress.accept("Loading PowerBank status history..."); loadStatusEvents(db, s);
        progress.accept("Loading return inspection queue..."); loadReturns(db,s);
        progress.accept("Loading rental pricing..."); loadPricing(db,s);
        return s;
    }

    // Expires the due reservations.
    private static void expireDueReservations(Connection db)throws SQLException {
        boolean ownsTransaction=db.getAutoCommit();
        if(ownsTransaction)db.setAutoCommit(false);
        try {
            List<long[]> expired=new ArrayList<>();
            try(Statement q=db.createStatement();ResultSet r=q.executeQuery("SELECT r.id,r.station_id,r.powerbank_id,COALESCE(p.status,'') bank_status FROM reservations r LEFT JOIN powerbanks p ON p.id=r.powerbank_id WHERE r.status IN ('PENDING','CONFIRMED') AND r.expires_at<=CURRENT_TIMESTAMP FOR UPDATE")) {
                while(r.next())expired.add(new long[]{r.getLong("id"),r.getLong("station_id"),r.getLong("powerbank_id"),"RESERVED".equals(r.getString("bank_status"))?1:0});
            }
            for(long[] reservation:expired) {
                try(PreparedStatement u=db.prepareStatement("UPDATE reservations SET status='EXPIRED' WHERE id=? AND status IN ('PENDING','CONFIRMED')")) {u.setLong(1,reservation[0]);u.executeUpdate();}
                if(reservation[2]>0&&reservation[3]==1) {
                    setPowerBankStatus(db,reservation[2],"AVAILABLE");
                    promoteWaitingForStation(db,reservation[1],reservation[2]);
                }
            }
            if(ownsTransaction)db.commit();
        } catch(SQLException exception) {
            if(ownsTransaction)db.rollback();
            throw exception;
        } finally {
            if(ownsTransaction)db.setAutoCommit(true);
        }
    }

    // Promotes the waiting for station.
    private static boolean promoteWaitingForStation(Connection db,long stationId,long bankId)throws SQLException {
        GlobalWaitingQueue queue=new GlobalWaitingQueue();
        try(PreparedStatement q=db.prepareStatement("SELECT id,user_id,station_id,created_at,status FROM waiting_list WHERE status='WAITING' ORDER BY created_at,id FOR UPDATE")) {
            try(ResultSet r=q.executeQuery()) {
                while(r.next())queue.enqueue(new WaitingRequest(r.getLong("id"),r.getLong("user_id"),r.getLong("station_id"),r.getString("created_at"),r.getString("status")));
            }
        }
        PowerBank available=new PowerBank(bankId,"AVAILABLE",stationId);
        WaitingRequest next=PowerBankService.assignNextWaitingRequest(queue,available);
        if(next==null)return false;
        try(PreparedStatement update=db.prepareStatement("UPDATE waiting_list SET status='FULFILLED' WHERE id=? AND status='WAITING'")) {
            update.setLong(1,next.getRequestId());
            if(update.executeUpdate()!=1)throw new SQLException("The selected waiting request changed before it could be assigned.");
        }
        try(PreparedStatement reservation=db.prepareStatement("INSERT INTO reservations (user_id,station_id,powerbank_id,status,expires_at) VALUES (?,?,?,'PENDING',DATE_ADD(CURRENT_TIMESTAMP,INTERVAL 15 MINUTE))")) {
            reservation.setLong(1,next.getCustomerId());reservation.setLong(2,stationId);reservation.setLong(3,bankId);reservation.executeUpdate();
        }
        setPowerBankStatus(db,bankId,"RESERVED");
        return true;
    }

    // Loads the stations.
    private void loadStations(Connection db, Snapshot s) throws SQLException {
        String sql = "SELECT st.id,st.name,st.status,st.total_capacity,COUNT(p.id) total, "
                + "SUM(CASE WHEN p.status='AVAILABLE' THEN 1 ELSE 0 END) available "
                + "FROM stations st LEFT JOIN powerbanks p ON p.station_id=st.id "
                + "GROUP BY st.id,st.name,st.status,st.total_capacity";
        try (Statement q = db.createStatement(); ResultSet rows = q.executeQuery(sql)) {
            while (rows.next()) {
                long id = rows.getLong("id");
                s.capacityById.put(id, rows.getInt("total_capacity"));
                s.stations.add(new Station(id, rows.getString("name"), rows.getInt("total"),
                        rows.getInt("available"), "ACTIVE".equals(rows.getString("status")), 0));
            }
        }
        Station[] sorted = s.stations.toArray(Station[]::new); Sorting.sortStationsByAvailability(sorted);
        for (Station st : sorted) s.stationRows.add(new Object[]{st.getId(), st.getName(), s.capacityById.get(st.getId()),
                st.getAvailablePowerBanks(), st.isActive() ? "ACTIVE" : "INACTIVE"});
    }

    // Loads the power banks.
    private void loadPowerBanks(Connection db, Snapshot s) throws SQLException {
        try (Statement q = db.createStatement(); ResultSet rows = q.executeQuery("SELECT id,station_id,status FROM powerbanks ORDER BY id")) {
            List<PowerBank> banks = new ArrayList<>();
            while (rows.next()) banks.add(new PowerBank(rows.getLong("id"), rows.getString("status"), rows.getLong("station_id")));
            s.inventory.buildFromSorted(banks.toArray(PowerBank[]::new));
        }
        PowerBank[] banks = s.inventory.inOrderTraversal();
        for (PowerBank bank : banks) s.powerBankRows.add(new Object[]{bank.getId(), bank.getStationId(), bank.getStatus()});
    }

    // Loads the reservations.
    private void loadReservations(Connection db, Snapshot s) throws SQLException {
        String sql = "SELECT id,user_id,station_id,powerbank_id,created_at,expires_at,status FROM reservations "
                + "WHERE status IN ('PENDING','CONFIRMED') ORDER BY created_at,id";
        try (Statement q = db.createStatement(); ResultSet rows = q.executeQuery(sql)) {
            while (rows.next()) {
                long id=rows.getLong("id"),bank = rows.getLong("powerbank_id"); if (rows.wasNull()) bank = -1;
                Timestamp expiry=rows.getTimestamp("expires_at");
                s.reservationExpiry.put(id,cellValue(expiry));
                if(expiry!=null)s.reservationDeadlines.put(id,expiry.getTime());
                s.reservations.enqueue(new Reservation(id, rows.getLong("user_id"), rows.getLong("station_id"),
                        bank, rows.getString("created_at"), rows.getString("status")));
            }
        }
        Reservation[] reservations = s.reservations.toArray(); Sorting.sortReservationsByDate(reservations);
        for (Reservation r : reservations) s.reservationRows.add(new Object[]{r.getId(), r.getCustomerId(), r.getStationId(),
                r.getPowerBankId() < 0 ? "" : r.getPowerBankId(), r.getReservationDate(),
                s.reservationExpiry.getOrDefault(r.getId(),""),formatRemaining(s.reservationDeadlines.get(r.getId())),r.getStatus()});
    }

    // Loads the waiting.
    private void loadWaiting(Connection db, Snapshot s) throws SQLException {
        String sql = "SELECT id,user_id,station_id,created_at,status FROM waiting_list "
                + "WHERE status IN ('WAITING','NOTIFIED') ORDER BY created_at,id";
        try (Statement q = db.createStatement(); ResultSet rows = q.executeQuery(sql)) {
            while (rows.next()) {
                long id=rows.getLong("id"), user=rows.getLong("user_id"), station=rows.getLong("station_id");
                String date=rows.getString("created_at"), status=rows.getString("status");
                if ("WAITING".equals(status)) s.waiting.enqueue(new WaitingRequest(id,user,station,date,status));
                else s.notifiedRows.add(new Object[]{id,user,station,date,status});
            }
        }
        int position=1;
        for (WaitingRequest request : s.waiting.toArray()) s.waitingRows.add(new Object[]{request.getRequestId(),position++,
                request.getCustomerId(),request.getPreferredStationId(),request.getRequestDate(),request.getStatus()});
        for (Object[] row : s.notifiedRows) s.waitingRows.add(new Object[]{row[0],"Notified",row[1],row[2],row[3],row[4]});
    }

    // Loads the rentals.
    private void loadRentals(Connection db, Snapshot s) throws SQLException {
        String sql="SELECT id,user_id,powerbank_id,pickup_station_id,status,start_time,end_time,final_cost,pricing_base_fee,price_per_minute,free_minutes,daily_max_fee FROM rentals ORDER BY start_time";
        try(Statement q=db.createStatement(); ResultSet rows=q.executeQuery(sql)) {
            while(rows.next()) {
                Timestamp start=rows.getTimestamp("start_time"), end=rows.getTimestamp("end_time");
                java.math.BigDecimal cost=rows.getBigDecimal("final_cost");
                RentalRecord r=new RentalRecord(rows.getLong("id"),rows.getLong("user_id"),rows.getLong("powerbank_id"),
                        rows.getLong("pickup_station_id"),0,start==null?null:start.toString(),
                        end==null?null:end.toString(),cost==null?0:cost.doubleValue());
                String status=rows.getString("status");
                if("ACTIVE".equals(status)) {
                    s.activeRentals.insert(r);
                    s.activePricing.put(r.getId(),new RentalPricing(start==null?System.currentTimeMillis():start.getTime(),rows.getBigDecimal("pricing_base_fee"),rows.getBigDecimal("price_per_minute"),rows.getInt("free_minutes"),rows.getBigDecimal("daily_max_fee")));
                } else { s.rentalHistory.insert(r); s.historyStatus.put(r.getId(),status); }
            }
        }
        for(RentalRecord r:s.activeRentals.toArray()) {
            RentalPricing pricing=s.activePricing.get(r.getId());long minutes=pricing.elapsedMinutes();
            s.activeRows.add(new Object[]{r.getId(),r.getCustomerId(),r.getPowerBankId(),r.getStartStationId(),r.getStartTime(),minutes,pricing.cost(minutes),"ACTIVE"});
        }
        for(RentalRecord r:s.rentalHistory.toArray()) s.historyRows.add(new Object[]{r.getId(),r.getCustomerId(),r.getPowerBankId(),r.getStartStationId(),r.getStartTime(),r.getEndTime(),r.getCost(),s.historyStatus.getOrDefault(r.getId(),"COMPLETED")});
    }

    // Loads the status events.
    private void loadStatusEvents(Connection db, Snapshot s) throws SQLException {

        String sql="SELECT id,powerbank_id,old_status,new_status,changed_at FROM powerbank_status_history ORDER BY id";
        try(Statement q=db.createStatement(); ResultSet rows=q.executeQuery(sql)) {
            while(rows.next()) {
                Timestamp changed=rows.getTimestamp("changed_at");
                s.statusHistory.insert(new StatusHistory(rows.getLong("id"),rows.getLong("powerbank_id"),
                        rows.getString("old_status"),rows.getString("new_status"),changed.toInstant().toString()));
            }
        }
        for(StatusHistory h:s.statusHistory.toArray()) s.statusRows.add(new Object[]{h.getEventId(),h.getPowerBankId(),
                h.getOldStatus()==null?"":h.getOldStatus(),h.getNewStatus(),h.getChangeDate()});
    }

    // Loads the returns.
    private void loadReturns(Connection db,Snapshot s)throws SQLException {
        try(Statement q=db.createStatement();ResultSet r=q.executeQuery("SELECT id,rental_id,powerbank_id,return_station_id,returned_at,duration_minutes,final_cost,status FROM ds_returns ORDER BY returned_at DESC,id DESC")) {
            while(r.next())s.returnRows.add(new Object[]{r.getLong("id"),r.getLong("rental_id"),r.getLong("powerbank_id"),
                    r.getLong("return_station_id"),r.getTimestamp("returned_at"),r.getInt("duration_minutes"),r.getBigDecimal("final_cost"),r.getString("status")});
        }
    }

    // Loads the pricing.
    private void loadPricing(Connection db,Snapshot s)throws SQLException {
        try(Statement q=db.createStatement();ResultSet r=q.executeQuery("SELECT id,base_fee,price_per_minute,free_minutes,daily_max_fee FROM ds_settings WHERE id=1")) {
            if(r.next())s.pricingRows.add(new Object[]{r.getInt("id"),r.getBigDecimal("base_fee"),r.getBigDecimal("price_per_minute"),r.getInt("free_minutes"),r.getBigDecimal("daily_max_fee")});
        }
    }

    // Shows the snapshot.
    private void showSnapshot(Snapshot s) {
        expirationRefreshRequested=false;
        activePricing=new HashMap<>(s.activePricing);
        reservationDeadlines=new HashMap<>(s.reservationDeadlines);
        stationChoices = new ArrayList<>();
        for (Station station : s.stations) {
            if (station.isActive()) stationChoices.add(new StationChoice(station.getId(), station.getName()));
        }
        setRows("Stations", s.stationRows); setRows("PowerBanks (BST)", s.powerBankRows);
        setRows("Reservations (Queue)", s.reservationRows); setRows("Global Waiting Queue", s.waitingRows);
        setRows("Active Rentals (Linked List)", s.activeRows); setRows("Rental History (Linked List)", s.historyRows);
        setRows("Status History", s.statusRows);setRows("Returns (Inspection Queue)",s.returnRows);
        setRows("Rental Pricing",s.pricingRows);
        // Sets the rows.
        setRows("Summary", Arrays.asList(new Object[][]{
                {"Stations", s.stations.size()},
                {"PowerBanks", s.inventory.count()},
                {"Open reservations", s.reservations.count()},
                {"Waiting customers", s.waiting.count()},
                {"Active rentals", s.activeRentals.count()},
                {"Completed rentals", s.rentalHistory.count()},
                {"Status events", s.statusHistory.count()}
        }));
        updateStructures(s);
        summary.setText("Stations: " + s.stations.size() + "   |   PowerBanks: " + s.inventory.count()
                + "   |   Waiting: " + s.waiting.count() + "   |   Active rentals: " + s.activeRentals.count());
    }

    // Fills the table with the rows returned by the query.
    private void setRows(String name, List<Object[]> rows) {
        DefaultTableModel model = tableModels.get(name);
        Object[] columns = new Object[model.getColumnCount()];
        for (int i = 0; i < columns.length; i++) columns[i] = model.getColumnName(i);
        model.setDataVector(rows.toArray(Object[][]::new), columns);
    }

    // Refreshes the active rental ticker.
    private void refreshActiveRentalTicker() {
        DefaultTableModel model=tableModels.get("Active Rentals (Linked List)");if(model==null)return;
        for(int row=0;row<model.getRowCount();row++) {
            long id=((Number)model.getValueAt(row,0)).longValue();RentalPricing pricing=activePricing.get(id);
            if(pricing!=null){long minutes=pricing.elapsedMinutes();model.setValueAt(minutes,row,5);model.setValueAt(pricing.cost(minutes),row,6);}
        }
        DefaultTableModel holds=tableModels.get("Reservations (Queue)");
        if(holds!=null)for(int row=0;row<holds.getRowCount();row++) {
            long id=((Number)holds.getValueAt(row,0)).longValue();
            String remaining=formatRemaining(reservationDeadlines.get(id));holds.setValueAt(remaining,row,6);
            if(remaining.equals("Expired")&&!expirationRefreshRequested){expirationRefreshRequested=true;refreshData();break;}
        }
    }

    // Formats the remaining.
    private static String formatRemaining(Long deadline) {
        if(deadline==null)return "—";
        long seconds=Math.max(0,(deadline-System.currentTimeMillis())/1000L);
        if(seconds==0)return "Expired";
        return String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);
    }

    // Returns the rental pricing.
    private record RentalPricing(long startedAt,BigDecimal base,BigDecimal rate,int freeMinutes,BigDecimal dailyCap) {
        // Returns the elapsed minutes.
        long elapsedMinutes(){long seconds=Math.max(0,(System.currentTimeMillis()-startedAt)/1000L);return Math.max(1,(seconds+59)/60);}
        // Returns the cost.
        BigDecimal cost(long minutes){BigDecimal total=(base==null?BigDecimal.ZERO:base).add((rate==null?BigDecimal.ZERO:rate).multiply(BigDecimal.valueOf(Math.max(0L,minutes-freeMinutes))));if(dailyCap!=null&&total.compareTo(dailyCap)>0)total=dailyCap;return total.setScale(2,java.math.RoundingMode.HALF_UP);}
    }

    // Returns the cell value.
    private static String cellValue(Object value) { return value == null ? "" : String.valueOf(value); }
    // Returns the env.
    private static String env(String key, String fallback) {
        String value=System.getenv(key); return value==null||value.isBlank()?fallback:value;
    }
    // Shows the error.
    private void showError(String message) { JOptionPane.showMessageDialog(frame,message,"Data Structures Manager",JOptionPane.ERROR_MESSAGE); }
    // Returns the database error.
    private static String databaseError(Throwable error) {
        String msg=error.getMessage()==null?"":error.getMessage();
        if(msg.toLowerCase(Locale.ROOT).contains("unknown database")) return "The Data Structures database '"+DEFAULT_DATABASE+"' does not exist yet. Create it using backend/src/main/java/datastructure/database/schema.sql.";
        if(msg.toLowerCase(Locale.ROOT).contains("access denied")&&msg.toLowerCase(Locale.ROOT).contains("to database")) return "The MySQL account can connect but does not have permission to use this database. Grant it access to the separate Data Structures database.";
        if(msg.toLowerCase(Locale.ROOT).contains("access denied")) return "MySQL rejected the saved login. Check DS_DB_USER and DS_DB_PASSWORD, then restart the manager.";
        if(msg.toLowerCase(Locale.ROOT).contains("communications link failure") || msg.toLowerCase(Locale.ROOT).contains("connection refused")) return "Could not reach MySQL. Start the MySQL service and confirm the host and port (default: localhost:3306).";
        if(msg.toLowerCase(Locale.ROOT).contains("doesn't exist")) return "The Data Structures database is missing one or more tables. Apply backend/src/main/java/datastructure/database/schema.sql, then refresh.";
        return "Could not connect to the Data Structures database. Check that MySQL is running and the saved database settings are correct.";
    }

    // Returns true if customer record.
    private static boolean isCustomerRecord(String title) {
        return title.equals("Reservations (Queue)") || title.equals("Global Waiting Queue");
    }

    // Returns the selected id.
    private Object selectedId(String title) {
        JTable table=tables.get(title); int selected=table.getSelectedRow();
        if(selected<0) { showError("Select a record first."); return null; }
        return tableModels.get(title).getValueAt(table.convertRowIndexToModel(selected),0);
    }

    // Starts the selected reservation.
    private void startSelectedReservation() {
        Object id=selectedId("Reservations (Queue)"); if(id==null)return;
        int confirm=JOptionPane.showConfirmDialog(frame,"Start the selected reservation now? Billing starts immediately.","Start rental",JOptionPane.YES_NO_OPTION);
        if(confirm!=JOptionPane.YES_OPTION)return;
        runLifecycleAction("Rental started",db->{
            try(PreparedStatement q=db.prepareStatement("SELECT user_id,station_id,powerbank_id,status,expires_at FROM reservations WHERE id=? FOR UPDATE")) {
                q.setObject(1,id);
                try(ResultSet r=q.executeQuery()) {
                    if(!r.next())throw new FriendlyOperationException("This reservation no longer exists. Refresh the list.");
                    if(!Set.of("PENDING","CONFIRMED").contains(r.getString("status")))throw new FriendlyOperationException("This reservation is no longer waiting to start.");
                    Timestamp expiry=r.getTimestamp("expires_at");
                    if(expiry!=null && expiry.before(new Timestamp(System.currentTimeMillis()))) {
                        long bank=r.getLong("powerbank_id"),station=r.getLong("station_id");
                        boolean wasReserved="RESERVED".equals(powerBankStatus(db,bank));
                        if(wasReserved)setPowerBankStatus(db,bank,"AVAILABLE");
                        try(PreparedStatement u=db.prepareStatement("UPDATE reservations SET status='EXPIRED' WHERE id=?")){u.setObject(1,id);u.executeUpdate();}
                        boolean promoted=wasReserved&&promoteWaitingForStation(db,station,bank);
                        if(!wasReserved)return "Reservation expired, but its PowerBank was already in another state and was left unchanged.";
                        return promoted?"Reservation expired; its PowerBank was assigned to the next waiting customer.":"Reservation expired; its PowerBank was released. Reserve again to continue.";
                    }
                    long user=r.getLong("user_id"),station=r.getLong("station_id"),bank=r.getLong("powerbank_id");
                    if(r.wasNull())throw new FriendlyOperationException("This reservation has no PowerBank assigned. Cancel it and reserve again.");
                    if(!"RESERVED".equals(powerBankStatus(db,bank)))throw new FriendlyOperationException("The PowerBank assigned to this reservation is no longer reserved. Refresh the list before continuing.");
                    insertRentalFromReservation(db,((Number)id).longValue(),user,station,bank);
                    setPowerBankStatus(db,bank,"RENTED");
                    try(PreparedStatement u=db.prepareStatement("UPDATE reservations SET status='ACTIVE' WHERE id=?")){u.setObject(1,id);u.executeUpdate();}
                    return "Rental started. The timer and per-minute charges begin now.";
                }
            }
        });
    }

    // Adds the rental from reservation.
    private static void insertRentalFromReservation(Connection db,long reservationId,long user,long station,long bank)throws SQLException {
        String price="SELECT base_fee,price_per_minute,free_minutes,daily_max_fee FROM ds_settings WHERE id=1";
        try(PreparedStatement p=db.prepareStatement(price);ResultSet r=p.executeQuery()) {
            if(!r.next())throw new SQLException("Pricing settings are missing.");
            try(PreparedStatement insert=db.prepareStatement("INSERT INTO rentals (reservation_id,user_id,powerbank_id,pickup_station_id,status,start_time,pricing_base_fee,price_per_minute,free_minutes,daily_max_fee) VALUES (?,?,?,?,'ACTIVE',CURRENT_TIMESTAMP,?,?,?,?)")) {
                insert.setLong(1,reservationId);insert.setLong(2,user);insert.setLong(3,bank);insert.setLong(4,station);insert.setBigDecimal(5,r.getBigDecimal("base_fee"));
                insert.setBigDecimal(6,r.getBigDecimal("price_per_minute"));insert.setInt(7,r.getInt("free_minutes"));
                BigDecimal cap=r.getBigDecimal("daily_max_fee");if(cap==null)insert.setNull(8,Types.DECIMAL);else insert.setBigDecimal(8,cap);insert.executeUpdate();
            }
        }
    }

    // Cancels the selected reservation.
    private void cancelSelectedReservation() {
        Object id=selectedId("Reservations (Queue)");if(id==null)return;cancelReservation(id);
    }

    // Cancels the reservation.
    private void cancelReservation(Object id) {
        runLifecycleAction("Reservation cancelled",db->{
            long[] released={-1,-1};
            try(PreparedStatement q=db.prepareStatement("SELECT r.powerbank_id,r.station_id,r.status,p.status bank_status FROM reservations r LEFT JOIN powerbanks p ON p.id=r.powerbank_id WHERE r.id=? FOR UPDATE")) {
                q.setObject(1,id);
                try(ResultSet r=q.executeQuery()) {
                    if(!r.next())throw new FriendlyOperationException("This reservation no longer exists. Refresh the list.");
                    if(!Set.of("PENDING","CONFIRMED").contains(r.getString("status")))throw new FriendlyOperationException("Only a reservation that has not started can be cancelled.");
                    long bank=r.getLong("powerbank_id");if(!r.wasNull()){
                        if(!"RESERVED".equals(r.getString("bank_status")))throw new FriendlyOperationException("The assigned PowerBank is no longer reserved. Refresh the data before cancelling this hold.");
                        released[0]=bank;released[1]=r.getLong("station_id");setPowerBankStatus(db,bank,"AVAILABLE");
                    }
                }
            }
            try(PreparedStatement u=db.prepareStatement("UPDATE reservations SET status='CANCELLED' WHERE id=?")){u.setObject(1,id);u.executeUpdate();}
            boolean promoted=released[0]>0&&promoteWaitingForStation(db,released[1],released[0]);
            return promoted?"Reservation cancelled. The PowerBank was assigned to the oldest eligible waiting customer.":"Reservation cancelled. The PowerBank is available again.";
        });
    }

    @FunctionalInterface private interface LifecycleAction { String run(Connection db)throws Exception; }
    // Runs the lifecycle action.
    private void runLifecycleAction(String successTitle,LifecycleAction action) {
        setBusy(true);
        new SwingWorker<String,Void>() {
            @Override protected String doInBackground()throws Exception {
                try(Connection db=connect()) {
                    db.setAutoCommit(false);
                    try {String message=action.run(db);db.commit();return message;}
                    catch(Exception ex){db.rollback();throw ex;}
                }
            }
            @Override protected void done() {
                setBusy(false);
                try {connectionState.setText(get());refreshData();}
                catch(Exception ex){Throwable cause=ex.getCause()==null?ex:ex.getCause();showError(friendlyError(successTitle,cause));}
            }
        }.execute();
    }

    // Updates the retire power bank.
    private void retirePowerBank(Object id) {
        runLifecycleAction("PowerBank",db->{
            try(PreparedStatement q=db.prepareStatement("SELECT status FROM powerbanks WHERE id=? FOR UPDATE")) {
                q.setObject(1,id);
                try(ResultSet r=q.executeQuery()) {
                    if(!r.next())throw new FriendlyOperationException("This PowerBank no longer exists.");
                    String state=r.getString(1);
                    if(state.equals("RETIRED"))return "This PowerBank is already retired.";
                    if(!Set.of("AVAILABLE","UNAVAILABLE","UNDER_MAINTENANCE").contains(state))
                        throw new FriendlyOperationException("This PowerBank cannot be retired while it is " + state.toLowerCase(Locale.ROOT).replace('_',' ') + ". Finish or cancel that workflow first.");
                }
            }
            setPowerBankStatus(db,((Number)id).longValue(),"RETIRED");
            return "PowerBank retired. Its status history is preserved.";
        });
    }

    // Runs the add station.
    private void executeAddStation(Object[] values) {
        runLifecycleAction("Station",db->{
            String name=String.valueOf(values[0]).trim();
            long capacity=((Number)values[1]).longValue();
            String stationStatus=String.valueOf(values[2]);
            long initialAvailable=((Number)values[3]).longValue();
            if(name.isEmpty())throw new FriendlyOperationException("Enter a station name.");
            if(capacity>Integer.MAX_VALUE)throw new FriendlyOperationException("Capacity is too large. Use a value up to 2,147,483,647.");
            if(initialAvailable>10_000)throw new FriendlyOperationException("Add at most 10,000 initial PowerBanks at a time.");
            if(initialAvailable>capacity)throw new FriendlyOperationException("Initial available PowerBanks cannot exceed station capacity.");
            if(initialAvailable>0&&!stationStatus.equals("ACTIVE"))
                throw new FriendlyOperationException("Initial available PowerBanks can only be added to an active station.");
            long stationId;
            try(PreparedStatement insert=db.prepareStatement("INSERT INTO stations (name,total_capacity,status) VALUES (?,?,?)",Statement.RETURN_GENERATED_KEYS)) {
                insert.setString(1,name);insert.setLong(2,capacity);insert.setString(3,stationStatus);insert.executeUpdate();
                try(ResultSet keys=insert.getGeneratedKeys()) {
                    if(!keys.next())throw new SQLException("MySQL did not return the new station ID.");
                    stationId=keys.getLong(1);
                }
            }
            if(initialAvailable>0) {
                try(PreparedStatement bank=db.prepareStatement("INSERT INTO powerbanks (station_id,status) VALUES (?,'AVAILABLE')")) {
                    for(long i=0;i<initialAvailable;i++){bank.setLong(1,stationId);bank.addBatch();}
                    bank.executeBatch();
                }
            }
            return "Station "+stationId+" created with capacity "+capacity+" and "+initialAvailable+" available PowerBank(s).";
        });
    }

    // Runs the add power bank.
    private void executeAddPowerBank(Object[] values) {
        runLifecycleAction("PowerBank",db->{
            long stationId=((Number)values[0]).longValue();
            String status=String.valueOf(values[1]);
            long quantity=((Number)values[2]).longValue();
            if(quantity<1||quantity>10_000)throw new FriendlyOperationException("Choose a quantity between 1 and 10,000.");
            ensureActiveStation(db,stationId);
            if(!Set.of("AVAILABLE","UNAVAILABLE","UNDER_MAINTENANCE").contains(status))
                throw new FriendlyOperationException("Choose Available, Under Maintenance, or Unavailable. Reserved and rented states are assigned by their workflows.");
            ensureStationHasDockingSlots(db,stationId,quantity,null);

            long promotedCount=0;
            if(status.equals("AVAILABLE")) {
                for(long i=0;i<quantity;i++) {
                    long id;
                    try(PreparedStatement insert=db.prepareStatement("INSERT INTO powerbanks (station_id,status) VALUES (?,'AVAILABLE')",Statement.RETURN_GENERATED_KEYS)) {
                        insert.setLong(1,stationId);insert.executeUpdate();
                        try(ResultSet keys=insert.getGeneratedKeys()) {
                            if(!keys.next())throw new SQLException("MySQL did not return the new PowerBank ID.");
                            id=keys.getLong(1);
                        }
                    }
                    if(promoteWaitingForStation(db,stationId,id))promotedCount++;
                }
            } else {
                try(PreparedStatement insert=db.prepareStatement("INSERT INTO powerbanks (station_id,status) VALUES (?,?)")) {
                    for(long i=0;i<quantity;i++){insert.setLong(1,stationId);insert.setString(2,status);insert.addBatch();}
                    insert.executeBatch();
                }
            }
            if(status.equals("AVAILABLE")&&promotedCount>0)
                return quantity+" PowerBanks added. "+promotedCount+" were assigned to the oldest eligible waiting customer(s) and therefore show RESERVED; "+(quantity-promotedCount)+" remain AVAILABLE.";
            return quantity+" PowerBanks added to station "+stationId+" with status "+status+".";
        });
    }

    // Runs the edit station.
    private void executeEditStation(Object stationId,Object[] values) {
        runLifecycleAction("Station",db->{
            long id=((Number)stationId).longValue();long capacity=((Number)values[1]).longValue();String status=String.valueOf(values[2]);
            try(PreparedStatement q=db.prepareStatement("SELECT COUNT(*) FROM powerbanks WHERE station_id=? AND status IN ('AVAILABLE','RESERVED','RETURNED_PENDING_REVIEW','UNDER_MAINTENANCE','UNAVAILABLE')")) {
                q.setLong(1,id);try(ResultSet r=q.executeQuery()){r.next();if(capacity<r.getLong(1))throw new FriendlyOperationException("Capacity cannot be lower than the "+r.getLong(1)+" PowerBanks currently docked at this station.");}
            }
            if(status.equals("INACTIVE")) {
                long open=0;
                try(PreparedStatement q=db.prepareStatement("SELECT (SELECT COUNT(*) FROM reservations WHERE station_id=? AND status IN ('PENDING','CONFIRMED'))+(SELECT COUNT(*) FROM rentals WHERE pickup_station_id=? AND status='ACTIVE')")) {
                    q.setLong(1,id);q.setLong(2,id);try(ResultSet r=q.executeQuery()){r.next();open=r.getLong(1);}
                }
                if(open>0)throw new FriendlyOperationException("This station has active reservations or rentals. Finish or cancel them before deactivating it.");
            }
            try(PreparedStatement update=db.prepareStatement("UPDATE stations SET name=?,total_capacity=?,status=? WHERE id=?")) {
                update.setString(1,String.valueOf(values[0]));update.setLong(2,capacity);update.setString(3,status);update.setLong(4,id);
                if(update.executeUpdate()==0)throw new FriendlyOperationException("This station no longer exists. Refresh the list.");
            }
            return "Station updated successfully.";
        });
    }

    // Runs the edit power bank.
    private void executeEditPowerBank(Object bankId,Object[] values) {
        runLifecycleAction("PowerBank",db->{
            long id=((Number)bankId).longValue();Long oldStation=null;String oldStatus;
            try(PreparedStatement q=db.prepareStatement("SELECT station_id,status FROM powerbanks WHERE id=? FOR UPDATE")) {
                q.setLong(1,id);try(ResultSet r=q.executeQuery()) {
                    if(!r.next())throw new FriendlyOperationException("This PowerBank no longer exists.");
                    long station=r.getLong("station_id");if(!r.wasNull())oldStation=station;oldStatus=r.getString("status");
                }
            }
            Long newStation=values[0]==null?null:((Number)values[0]).longValue();String newStatus=String.valueOf(values[1]);
            if(newStation==null)throw new FriendlyOperationException("Choose a station for this PowerBank.");
            ensureActiveStation(db,newStation);
            if(Set.of("RESERVED","RENTED","RETURNED_PENDING_REVIEW").contains(oldStatus)
                    && (!Objects.equals(oldStation,newStation)||!oldStatus.equals(newStatus)))
                throw new FriendlyOperationException("This PowerBank is part of an active reservation, rental, or return review. Complete that workflow before editing it.");
            if(Set.of("RESERVED","RENTED","RETURNED_PENDING_REVIEW").contains(newStatus)&&!oldStatus.equals(newStatus))
                throw new FriendlyOperationException("Reservation, rental, and return states are assigned by their workflow actions. Choose Available, Under Maintenance, Unavailable, or Retired.");
            if(Set.of("AVAILABLE","UNDER_MAINTENANCE","UNAVAILABLE").contains(newStatus)
                    &&(!Objects.equals(oldStation,newStation)||!oldStatus.equals(newStatus)))
                ensureStationHasDockingSlot(db,newStation,id);
            try(PreparedStatement update=db.prepareStatement("UPDATE powerbanks SET station_id=?,status=? WHERE id=?")) {
                update.setLong(1,newStation);update.setString(2,newStatus);update.setLong(3,id);update.executeUpdate();
            }
            boolean promoted=newStatus.equals("AVAILABLE")&&promoteWaitingForStation(db,newStation,id);
            return promoted?"PowerBank updated and reserved for the oldest eligible waiting customer.":"PowerBank updated successfully.";
        });
    }

    // Makes sure the station has docking slot exists.
    private static void ensureStationHasDockingSlot(Connection db,long stationId,Long excludedBank)throws SQLException,FriendlyOperationException {
        ensureStationHasDockingSlots(db,stationId,1,excludedBank);
    }

    // Makes sure the station has docking slots exists.
    private static void ensureStationHasDockingSlots(Connection db,long stationId,long requiredSlots,Long excludedBank)throws SQLException,FriendlyOperationException {
        if(requiredSlots<1)throw new FriendlyOperationException("Add at least one PowerBank.");
        try(PreparedStatement q=db.prepareStatement("SELECT s.total_capacity,(SELECT COUNT(*) FROM powerbanks p WHERE p.station_id=s.id AND p.status IN ('AVAILABLE','RESERVED','RETURNED_PENDING_REVIEW','UNDER_MAINTENANCE','UNAVAILABLE') AND (? IS NULL OR p.id<>?)) AS docked FROM stations s WHERE s.id=? FOR UPDATE")) {
            if(excludedBank==null){q.setNull(1,Types.BIGINT);q.setNull(2,Types.BIGINT);}else{q.setLong(1,excludedBank);q.setLong(2,excludedBank);}q.setLong(3,stationId);
            try(ResultSet r=q.executeQuery()) {
                if(!r.next())throw new FriendlyOperationException("That station does not exist.");
                long docked=r.getLong("docked"),capacity=r.getLong("total_capacity");
                if(docked+requiredSlots>capacity)throw new FriendlyOperationException("Station "+stationId+" has only "+Math.max(0,capacity-docked)+" free slot(s), but "+requiredSlots+" PowerBanks were requested.");
            }
        }
    }

    // Updates the return selected rental.
    private void returnSelectedRental() {
        Object rentalId=selectedId("Active Rentals (Linked List)");if(rentalId==null)return;
        setBusy(true);
        new SwingWorker<List<StationChoice>,Void>() {
            @Override protected List<StationChoice> doInBackground()throws Exception {
                List<StationChoice> choices=new ArrayList<>();
                String sql="SELECT s.id,s.name,s.total_capacity,COALESCE(SUM(CASE WHEN p.status IN ('AVAILABLE','RESERVED','RETURNED_PENDING_REVIEW','UNDER_MAINTENANCE','UNAVAILABLE') THEN 1 ELSE 0 END),0) docked FROM stations s LEFT JOIN powerbanks p ON p.station_id=s.id WHERE s.status='ACTIVE' GROUP BY s.id,s.name,s.total_capacity HAVING docked<s.total_capacity ORDER BY s.id";
                try(Connection db=connect();Statement q=db.createStatement();ResultSet rows=q.executeQuery(sql)) {
                    while(rows.next()) {
                        int free=rows.getInt("total_capacity")-rows.getInt("docked");
                        choices.add(new StationChoice(rows.getLong("id"),rows.getString("name")+" — "+free+" free slot"+(free==1?"":"s")));
                    }
                }
                return choices;
            }
            @Override protected void done() {
                setBusy(false);
                try {
                    List<StationChoice> choices=get();
                    if(choices.isEmpty()){showError("No active station has an empty return slot right now. Try again after a slot becomes available.");return;}
                    JComboBox<StationChoice> selector=new JComboBox<>(choices.toArray(StationChoice[]::new));
                    int result=JOptionPane.showConfirmDialog(frame,selector,"Choose return station",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE);
                    if(result!=JOptionPane.OK_OPTION)return;
                    StationChoice station=(StationChoice)selector.getSelectedItem();if(station==null)return;
                    int confirm=JOptionPane.showConfirmDialog(frame,"Return this PowerBank to "+station.name+"? The per-minute total will be finalized now.","Confirm return",JOptionPane.YES_NO_OPTION);
                    if(confirm==JOptionPane.YES_OPTION)completeReturn(rentalId,station.id);
                } catch(Exception ex){Throwable cause=ex.getCause()==null?ex:ex.getCause();showError(friendlyError("Return",cause));}
            }
        }.execute();
    }

    // Updates the complete return.
    private void completeReturn(Object rentalId,long stationId) {
        runLifecycleAction("Return",db->{
            long userId,bankId;Timestamp started;BigDecimal base,rate,cap;int free;String status;
            try(PreparedStatement q=db.prepareStatement("SELECT user_id,powerbank_id,start_time,status,pricing_base_fee,price_per_minute,free_minutes,daily_max_fee FROM rentals WHERE id=? FOR UPDATE")) {
                q.setObject(1,rentalId);
                try(ResultSet r=q.executeQuery()) {
                    if(!r.next())throw new FriendlyOperationException("This rental could not be found. Refresh and try again.");
                    userId=r.getLong("user_id");bankId=r.getLong("powerbank_id");started=r.getTimestamp("start_time");status=r.getString("status");
                    base=r.getBigDecimal("pricing_base_fee");rate=r.getBigDecimal("price_per_minute");free=r.getInt("free_minutes");cap=r.getBigDecimal("daily_max_fee");
                }
            }
            if(!"ACTIVE".equals(status))throw new FriendlyOperationException("This rental has already been returned.");
            int capacity;String stationStatus;
            try(PreparedStatement q=db.prepareStatement("SELECT total_capacity,status FROM stations WHERE id=? FOR UPDATE")) {
                q.setLong(1,stationId);
                try(ResultSet r=q.executeQuery()) {
                    if(!r.next())throw new FriendlyOperationException("That return station does not exist. Refresh the station list.");
                    capacity=r.getInt("total_capacity");stationStatus=r.getString("status");
                }
            }
            if(!"ACTIVE".equals(stationStatus))throw new FriendlyOperationException("This station is not accepting returns right now.");
            int docked;
            try(PreparedStatement q=db.prepareStatement("SELECT COUNT(*) FROM powerbanks WHERE station_id=? AND status IN ('AVAILABLE','RESERVED','RETURNED_PENDING_REVIEW','UNDER_MAINTENANCE','UNAVAILABLE')")) {
                q.setLong(1,stationId);try(ResultSet r=q.executeQuery()){r.next();docked=r.getInt(1);}
            }
            if(docked>=capacity)throw new FriendlyOperationException("This station is full. Choose a station with an empty return slot.");
            Timestamp now=new Timestamp(System.currentTimeMillis());
            long seconds=Math.max(0,(now.getTime()-started.getTime())/1000L);
            int minutes=(int)Math.max(1,(seconds+59)/60);
            BigDecimal cost=base.add(rate.multiply(BigDecimal.valueOf(Math.max(0L,(long)minutes-free))));
            if(cap!=null&&cost.compareTo(cap)>0)cost=cap;
            cost=cost.setScale(2,java.math.RoundingMode.HALF_UP);
            try(PreparedStatement update=db.prepareStatement("UPDATE rentals SET status='COMPLETED',end_time=?,duration_minutes=?,final_cost=? WHERE id=?")) {
                update.setTimestamp(1,now);update.setInt(2,minutes);update.setBigDecimal(3,cost);update.setObject(4,rentalId);update.executeUpdate();
            }
            setPowerBankStatus(db,bankId,"RETURNED_PENDING_REVIEW");
            try(PreparedStatement update=db.prepareStatement("UPDATE powerbanks SET station_id=? WHERE id=?")) {
                update.setLong(1,stationId);update.setLong(2,bankId);update.executeUpdate();
            }
            try(PreparedStatement insert=db.prepareStatement("INSERT INTO ds_returns (rental_id,powerbank_id,return_station_id,returned_at,duration_minutes,final_cost,status) VALUES (?,?,?,?,?,?,'PENDING_REVIEW')")) {
                insert.setObject(1,rentalId);insert.setLong(2,bankId);insert.setLong(3,stationId);insert.setTimestamp(4,now);insert.setInt(5,minutes);insert.setBigDecimal(6,cost);insert.executeUpdate();
            }
            return "PowerBank returned. Final duration: "+minutes+" minutes; total: EGP "+cost+". It is waiting for inspection.";
        });
    }

    // Reviews the selected return.
    private void reviewSelectedReturn(String decision) {
        Object returnId=selectedId("Returns (Inspection Queue)");if(returnId==null)return;
        int row=tables.get("Returns (Inspection Queue)").convertRowIndexToModel(tables.get("Returns (Inspection Queue)").getSelectedRow());
        long bank=((Number)tableModels.get("Returns (Inspection Queue)").getValueAt(row,2)).longValue();
        String current=String.valueOf(tableModels.get("Returns (Inspection Queue)").getValueAt(row,7));
        if(!Set.of("PENDING_REVIEW","REQUIRES_MANUAL_REVIEW").contains(current)){showError("This return has already been decided. Only pending or manually flagged returns can be reviewed.");return;}
        String action=switch(decision){case "APPROVED"->"Approve this return inspection and make the PowerBank available?";case "REJECTED"->"Reject this return and mark the PowerBank unavailable until repaired?";default->"Flag this return for a manual inspection?";};
        if(JOptionPane.showConfirmDialog(frame,action,"Review returned PowerBank",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
        runLifecycleAction("Return inspection",db->{
            try(PreparedStatement q=db.prepareStatement("SELECT status FROM ds_returns WHERE id=? FOR UPDATE")) {
                q.setObject(1,returnId);try(ResultSet r=q.executeQuery()) {
                    if(!r.next())throw new FriendlyOperationException("This return request no longer exists.");
                    if(!Set.of("PENDING_REVIEW","REQUIRES_MANUAL_REVIEW").contains(r.getString(1)))throw new FriendlyOperationException("This return was already reviewed.");
                }
            }
            try(PreparedStatement update=db.prepareStatement("UPDATE ds_returns SET status=? WHERE id=?")) {
                update.setString(1,decision);update.setObject(2,returnId);update.executeUpdate();
            }
            boolean promoted=false;
            if(decision.equals("APPROVED")) {
                setPowerBankStatus(db,bank,"AVAILABLE");
                long station;
                try(PreparedStatement q=db.prepareStatement("SELECT return_station_id FROM ds_returns WHERE id=?")){q.setObject(1,returnId);try(ResultSet r=q.executeQuery()){r.next();station=r.getLong(1);}}
                promoted=promoteWaitingForStation(db,station,bank);
            }
            if(decision.equals("REJECTED"))setPowerBankStatus(db,bank,"UNAVAILABLE");
            if(decision.equals("REQUIRES_MANUAL_REVIEW"))return "Return flagged for manual review; the PowerBank remains unavailable.";
            if(decision.equals("REJECTED"))return "Return rejected. The PowerBank was marked unavailable until repair.";
            return promoted?"Inspection approved. The PowerBank was reserved for the oldest eligible waiting customer.":"Inspection approved. The PowerBank is available at its return station.";
        });
    }

    // Runs the add customer record.
    private void executeAddCustomerRecord(String title, Object[] values) {
        setBusy(true);
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception {
                try (Connection db = connect()) {
                    db.setAutoCommit(false);
                    try {
                        long userId;
                        try (PreparedStatement customer = db.prepareStatement(
                                "INSERT INTO customers (display_name) VALUES ('GUI Customer')", Statement.RETURN_GENERATED_KEYS)) {
                            customer.executeUpdate();
                            try (ResultSet keys = customer.getGeneratedKeys()) {
                                if (!keys.next()) throw new SQLException("MySQL did not return a new customer ID.");
                                userId = keys.getLong(1);
                            }
                        }
                        long stationId = ((Number) values[0]).longValue();
                        ensureActiveStation(db,stationId);
                        if (title.equals("Global Waiting Queue")) {
                            try (PreparedStatement insert = db.prepareStatement("INSERT INTO waiting_list (user_id,station_id,status) VALUES (?,?,'WAITING')")) {
                                insert.setLong(1, userId); insert.setLong(2, stationId); insert.executeUpdate();
                            }
                            long availableBank = findAvailablePowerBank(db, stationId);
                            if (availableBank >= 0) promoteWaitingForStation(db, stationId, availableBank);
                            db.commit();
                            return "Customer " + userId + " joined the global waiting queue for " + stationChoices.stream().filter(s->s.id==stationId).map(StationChoice::name).findFirst().orElse("station " + stationId) + ". Any available unit was assigned to the oldest eligible request.";
                        } else {
                            long bankId = findAvailablePowerBank(db, stationId);
                            if(bankId>=0 && promoteWaitingForStation(db,stationId,bankId)) bankId=-1;
                            if (bankId < 0) {
                                try(PreparedStatement waiting=db.prepareStatement("INSERT INTO waiting_list (user_id,station_id,status) VALUES (?,?,'WAITING')")) {
                                    waiting.setLong(1,userId);waiting.setLong(2,stationId);waiting.executeUpdate();
                                }
                                db.commit();
                                return "No PowerBank is available at this station. Customer " + userId + " was added to the waiting queue.";
                            }
                            if (title.equals("Reservations (Queue)")) {
                                try (PreparedStatement insert = db.prepareStatement("INSERT INTO reservations (user_id,station_id,powerbank_id,status,expires_at) VALUES (?,?,?,'PENDING',DATE_ADD(CURRENT_TIMESTAMP,INTERVAL 15 MINUTE))")) {
                                    insert.setLong(1,userId); insert.setLong(2,stationId); insert.setLong(3,bankId); insert.executeUpdate();
                                }
                                setPowerBankStatus(db, bankId, "RESERVED");
                                db.commit();
                                return "Reservation created for customer " + userId + ". Start the rental within 15 minutes.";
                            }
                        }
                        db.commit();
                        return title + " saved successfully.";
                    } catch (Exception exception) { db.rollback(); throw exception; }
                }
            }
            @Override protected void done() {
                setBusy(false);
                try { connectionState.setText(get()); refreshData(); }
                catch (Exception exception) {
                    Throwable cause=exception.getCause()==null?exception:exception.getCause();
                    showError(friendlyError(title,cause)); connectionState.setText("Save failed. Review the message and try again.");
                }
            }
        }.execute();
    }

    // Finds the available power bank.
    private static long findAvailablePowerBank(Connection db, long stationId) throws SQLException {
        try (PreparedStatement query = db.prepareStatement("SELECT id,station_id,status FROM powerbanks WHERE station_id=? AND status='AVAILABLE' ORDER BY id FOR UPDATE")) {
            query.setLong(1, stationId);
            try (ResultSet rows=query.executeQuery()) {
                List<PowerBank> choices=new ArrayList<>();
                while(rows.next()) choices.add(new PowerBank(rows.getLong("id"),rows.getString("status"),rows.getLong("station_id")));
                if(choices.isEmpty()) return -1;
                PowerBankBST tree=new PowerBankBST(); tree.buildFromSorted(choices.toArray(PowerBank[]::new));
                PowerBank available=PowerBankService.selectAvailablePowerBank(tree,stationId);
                return available==null?-1:available.getId();
            }
        }
    }

    // Makes sure the active station exists.
    private static void ensureActiveStation(Connection db,long stationId)throws SQLException,FriendlyOperationException {
        try(PreparedStatement query=db.prepareStatement("SELECT status FROM stations WHERE id=?")) {
            query.setLong(1,stationId);
            try(ResultSet row=query.executeQuery()) {
                if(!row.next()) throw new FriendlyOperationException("Station " + stationId + " does not exist. Choose a station from the list.");
                if(!"ACTIVE".equals(row.getString(1))) throw new FriendlyOperationException("Station " + stationId + " is inactive. Choose an active station.");
            }
        }
    }

    // Sets the power bank status.
    private static void setPowerBankStatus(Connection db,long bankId,String status)throws SQLException {
        String current;
        try(PreparedStatement query=db.prepareStatement("SELECT status FROM powerbanks WHERE id=? FOR UPDATE")) {
            query.setLong(1,bankId);
            try(ResultSet row=query.executeQuery()) {
                if(!row.next()) throw new SQLException("The assigned PowerBank no longer exists.");
                current=row.getString(1);
            }
        }
        if(!PowerBankService.canTransitionPowerBankStatus(current,status))
            throw new SQLException("Invalid PowerBank status transition from " + current + " to " + status + ".");
        if(current.equals(status)) return;
        try(PreparedStatement update=db.prepareStatement("UPDATE powerbanks SET status=? WHERE id=? AND status=?")) {
            update.setString(1,status); update.setLong(2,bankId); update.setString(3,current);
            if(update.executeUpdate()!=1) throw new SQLException("The PowerBank status changed before the update could be saved.");
        }
    }

    // Returns the power bank status.
    private static String powerBankStatus(Connection db,long bankId)throws SQLException {
        try(PreparedStatement q=db.prepareStatement("SELECT status FROM powerbanks WHERE id=?")) {
            q.setLong(1,bankId);try(ResultSet r=q.executeQuery()){return r.next()?r.getString(1):null;}
        }
    }

    // Returns the friendly error.
    private static String friendlyError(String title,Throwable error) {
        if(error instanceof FriendlyOperationException) return error.getMessage();
        SQLException sql=findSqlException(error);
        if(sql==null) return "Could not save " + title + ". Check the entered values and try again.";
        String raw=String.valueOf(sql.getMessage()).toLowerCase(Locale.ROOT);
        switch(sql.getErrorCode()) {
            case 1146: return "A required table is missing from the Data Structures database. Apply backend/src/main/java/datastructure/database/schema.sql, then restart the manager.";
            case 1045: return "MySQL rejected the saved database login. Check the user name and password in run-gui.ps1 settings.";
            case 1044: case 1142: return "The MySQL account does not have enough permission for this change. Grant it access to the Data Structures database.";
            case 1452: return raw.contains("station") || raw.contains("pickup_station")
                    ? "That station number does not exist. Choose a station from the list and try again."
                    : (raw.contains("powerbank") ? "That PowerBank is no longer available. Refresh the data and try again."
                    : "A linked record does not exist anymore. Refresh and choose a valid item.");
            case 1451: return raw.contains("status_history") || raw.contains("fk_ds_status_bank")
                    ? "This PowerBank cannot be deleted because its status history must be retained. Change its status to RETIRED instead."
                    : (raw.contains("powerbank") ? "This PowerBank is linked to a reservation or rental and cannot be deleted. Set it to RETIRED instead."
                    : "This item is still used by another record. Remove or reassign those records first.");
            case 1062: return "A record with the same unique value already exists. Check for duplicates.";
            case 1048: return "A required value is missing. Complete the required fields and try again.";
            case 1054: return "This database is using an older table layout. Restart the manager so it can add the required Data Structures columns.";
            case 1264: return "A number is outside the allowed range. Use a non-negative value within the field limit.";
            case 1406: return "One of the text values is too long. Shorten it and try again.";
            case 1265: case 1366: return "One of the values has an invalid format. Choose a listed status and check numeric fields.";
            default: return "Could not save " + title + ". Check station availability and required values, then try again.";
        }
    }

    // Finds the sql exception.
    private static SQLException findSqlException(Throwable error) {
        for(Throwable current=error;current!=null;current=current.getCause()) if(current instanceof SQLException sql) return sql;
        return null;
    }

    // Returns the station choice.
    private record StationChoice(long id,String name) {
        @Override public String toString() { return id + " — " + name; }
    }
    private static final class FriendlyOperationException extends Exception {
        private static final long serialVersionUID = 1L;
        // Updates the friendly operation exception.
        FriendlyOperationException(String message) { super(message); }
    }

    // Returns the table spec.
    private record TableSpec(String table, String query, String[] headers, int keyIndex, Field[] fields) {}
    // Returns the field.
    private record Field(String column, String label, int displayIndex, boolean numeric, boolean decimal,
                         boolean nullable, String[] options, String defaultValue, boolean stationReference) {
        // Returns the text.
        static Field text(String c,String l,int i){return new Field(c,l,i,false,false,false,null,"",false);}
        // Returns the text.
        static Field text(String c,String l,int i,boolean n){return new Field(c,l,i,false,false,n,null,"",false);}
        // Returns the number.
        static Field number(String c,String l,int i){return new Field(c,l,i,true,false,false,null,"",false);}
        // Returns the number.
        static Field number(String c,String l,int i,boolean n){return new Field(c,l,i,true,false,n,null,"",false);}
        // Returns the decimal.
        static Field decimal(String c,String l,int i,boolean n){return new Field(c,l,i,false,true,n,null,"",false);}
        // Returns the choice.
        static Field choice(String c,String l,int i,String... o){return new Field(c,l,i,false,false,false,o,o[0],false);}
        // Returns the station.
        static Field station(String c,String l,int i){return new Field(c,l,i,true,false,false,null,"",true);}
    }

    private static final class Snapshot {
        final List<Station> stations=new ArrayList<>();
        final Map<Long,Integer> capacityById=new HashMap<>();
        final Map<Long,String> historyStatus=new HashMap<>();
        final Map<Long,String> reservationExpiry=new HashMap<>();
        final Map<Long,Long> reservationDeadlines=new HashMap<>();
        final Map<Long,RentalPricing> activePricing=new HashMap<>();
        final List<Object[]> stationRows=new ArrayList<>(), powerBankRows=new ArrayList<>(), reservationRows=new ArrayList<>();
        final List<Object[]> waitingRows=new ArrayList<>(), notifiedRows=new ArrayList<>(), activeRows=new ArrayList<>();
        final List<Object[]> historyRows=new ArrayList<>(), statusRows=new ArrayList<>(),returnRows=new ArrayList<>(),pricingRows=new ArrayList<>();
        final PowerBankBST inventory=new PowerBankBST();
        final ReservationQueue reservations=new ReservationQueue();
        final GlobalWaitingQueue waiting=new GlobalWaitingQueue();
        final ActiveRentalList activeRentals=new ActiveRentalList();
        final RentalHistoryList rentalHistory=new RentalHistoryList();
        final StatusHistoryList statusHistory=new StatusHistoryList();
    }
}
