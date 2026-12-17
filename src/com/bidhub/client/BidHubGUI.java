package com.bidhub.client;

import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.BidRecord;
import com.bidhub.shared.ClientCallback;
import com.bidhub.shared.Protocol;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.text.NumberFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Java Swing Desktop GUI for BidHub Live Auction & Chat.
 * Displays real-time auction lots, countdown timers, bidding controls,
 * bid history, online users, live chat, and server connection status.
 */
public class BidHubGUI extends JFrame implements ClientCallback {
    private static final Color BG_DARK = new Color(24, 31, 44);
    private static final Color PANEL_BG = new Color(34, 43, 60);
    private static final Color ACCENT = new Color(245, 158, 11);
    private static final Color SUCCESS = new Color(34, 197, 94);
    private static final Color DANGER = new Color(239, 68, 68);
    private static final Color TEXT_LIGHT = new Color(241, 245, 249);
    private static final Color TEXT_MUTED = new Color(148, 163, 184);

    private final BidHubClient client;
    private final Map<Integer, AuctionItem> auctions = new LinkedHashMap<>();
    private final NumberFormat currencyFmt = NumberFormat.getIntegerInstance(new Locale("id", "ID"));

    private String currentUser;
    private String lastHost = "127.0.0.1";
    private int lastPort = Protocol.DEFAULT_PORT;
    private int selectedAuctionId = -1;

    // Header widgets
    private JLabel statusBadge;
    private JLabel userLabel;
    private JButton reconnectBtn;

    // Left: Auction list
    private DefaultListModel<String> auctionListModel;
    private JList<String> auctionJList;
    private final java.util.List<Integer> auctionIdOrder = new java.util.ArrayList<>();

    // Center: Selected auction details & bidding
    private JLabel itemTitleLabel;
    private JLabel itemDescLabel;
    private JLabel currentBidLabel;
    private JLabel highestBidderLabel;
    private JLabel timerLabel;
    private JLabel lotStatusLabel;
    private JTextField customBidField;
    private JButton bidPlus50Btn;
    private JButton bidPlus100Btn;
    private JButton placeBidBtn;
    private JButton createAuctionBtn;
    private DefaultTableModel historyTableModel;

    // Right: Live chat & online users
    private JTextArea chatArea;
    private JTextField chatInput;
    private JButton sendChatBtn;
    private DefaultListModel<String> onlineUsersModel;

    // Local 1-second UI countdown smoother
    private Timer localUiTimer;

    public BidHubGUI() {
        super("BidHub — Live Auction & Chat (EF234302 OOP)");
        this.client = new BidHubClient(this);
        initComponents();
        setSize(1120, 680);
        setMinimumSize(new Dimension(960, 600));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                client.logout();
                dispose();
                System.exit(0);
            }
        });

        localUiTimer = new Timer(1000, e -> tickLocalCountdowns());
        localUiTimer.start();
    }

    private void initComponents() {
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(BG_DARK);
        root.setBorder(new EmptyBorder(10, 12, 10, 12));
        setContentPane(root);

        // Top Bar
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(PANEL_BG);
        topBar.setBorder(new EmptyBorder(10, 14, 10, 14));

        JLabel brand = new JLabel("BidHub Live Auction");
        brand.setFont(new Font("SansSerif", Font.BOLD, 18));
        brand.setForeground(ACCENT);

        JPanel rightStatus = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        rightStatus.setOpaque(false);

        userLabel = new JLabel("Not logged in");
        userLabel.setForeground(TEXT_LIGHT);
        userLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));

        statusBadge = new JLabel(" DISCONNECTED ");
        statusBadge.setOpaque(true);
        statusBadge.setBackground(DANGER);
        statusBadge.setForeground(Color.WHITE);
        statusBadge.setFont(new Font("SansSerif", Font.BOLD, 12));

        reconnectBtn = new JButton("Reconnect");
        reconnectBtn.setVisible(false);
        reconnectBtn.addActionListener(e -> showLoginDialog());

        rightStatus.add(userLabel);
        rightStatus.add(statusBadge);
        rightStatus.add(reconnectBtn);

        topBar.add(brand, BorderLayout.WEST);
        topBar.add(rightStatus, BorderLayout.EAST);
        root.add(topBar, BorderLayout.NORTH);

        // Left Panel: Auction Lots
        JPanel leftPanel = new JPanel(new BorderLayout(6, 6));
        leftPanel.setBackground(PANEL_BG);
        leftPanel.setBorder(new EmptyBorder(10, 10, 10, 10));
        leftPanel.setPreferredSize(new Dimension(250, 0));

        JLabel lotsHeader = new JLabel("Auction Lots");
        lotsHeader.setForeground(TEXT_LIGHT);
        lotsHeader.setFont(new Font("SansSerif", Font.BOLD, 14));
        leftPanel.add(lotsHeader, BorderLayout.NORTH);

        auctionListModel = new DefaultListModel<>();
        auctionJList = new JList<>(auctionListModel);
        auctionJList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        auctionJList.setBackground(BG_DARK);
        auctionJList.setForeground(TEXT_LIGHT);
        auctionJList.setFont(new Font("SansSerif", Font.PLAIN, 13));
        auctionJList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int idx = auctionJList.getSelectedIndex();
                if (idx >= 0 && idx < auctionIdOrder.size()) {
                    selectedAuctionId = auctionIdOrder.get(idx);
                    refreshSelectedAuctionView();
                    client.requestBidHistory(selectedAuctionId);
                }
            }
        });
        leftPanel.add(new JScrollPane(auctionJList), BorderLayout.CENTER);

        createAuctionBtn = new JButton("+ Create New Lot");
        createAuctionBtn.setBackground(ACCENT);
        createAuctionBtn.setForeground(Color.BLACK);
        createAuctionBtn.setFont(new Font("SansSerif", Font.BOLD, 12));
        createAuctionBtn.addActionListener(e -> showCreateAuctionDialog());
        leftPanel.add(createAuctionBtn, BorderLayout.SOUTH);

        // Center Panel: Active Lot + Bidding + Bid History
        JPanel centerPanel = new JPanel(new BorderLayout(8, 8));
        centerPanel.setOpaque(false);

        JPanel detailCard = new JPanel(new BorderLayout(8, 8));
        detailCard.setBackground(PANEL_BG);
        detailCard.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel titleBox = new JPanel(new GridLayout(2, 1, 2, 2));
        titleBox.setOpaque(false);
        itemTitleLabel = new JLabel("Select an auction lot");
        itemTitleLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        itemTitleLabel.setForeground(TEXT_LIGHT);
        itemDescLabel = new JLabel("Live pricing and countdown will appear here.");
        itemDescLabel.setForeground(TEXT_MUTED);
        titleBox.add(itemTitleLabel);
        titleBox.add(itemDescLabel);
        detailCard.add(titleBox, BorderLayout.NORTH);

        JPanel statsGrid = new JPanel(new GridLayout(2, 2, 10, 8));
        statsGrid.setOpaque(false);
        statsGrid.setBorder(new EmptyBorder(8, 0, 8, 0));

        currentBidLabel = makeStatLabel("Current Bid: -", ACCENT, 17);
        highestBidderLabel = makeStatLabel("Highest Bidder: -", TEXT_LIGHT, 14);
        timerLabel = makeStatLabel("Time Left: --:--", SUCCESS, 15);
        lotStatusLabel = makeStatLabel("Status: -", TEXT_MUTED, 14);

        statsGrid.add(currentBidLabel);
        statsGrid.add(timerLabel);
        statsGrid.add(highestBidderLabel);
        statsGrid.add(lotStatusLabel);
        detailCard.add(statsGrid, BorderLayout.CENTER);

        JPanel bidControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        bidControls.setOpaque(false);
        bidPlus50Btn = new JButton("+ Rp 50.000");
        bidPlus100Btn = new JButton("+ Rp 100.000");
        customBidField = new JTextField(10);
        placeBidBtn = new JButton("Place Bid");
        placeBidBtn.setBackground(SUCCESS);
        placeBidBtn.setForeground(Color.BLACK);
        placeBidBtn.setFont(new Font("SansSerif", Font.BOLD, 12));

        bidPlus50Btn.addActionListener(e -> quickBid(50000));
        bidPlus100Btn.addActionListener(e -> quickBid(100000));
        placeBidBtn.addActionListener(e -> submitCustomBid());

        bidControls.add(bidPlus50Btn);
        bidControls.add(bidPlus100Btn);
        bidControls.add(new JLabel("Custom:"));
        bidControls.add(customBidField);
        bidControls.add(placeBidBtn);
        detailCard.add(bidControls, BorderLayout.SOUTH);

        centerPanel.add(detailCard, BorderLayout.NORTH);

        // Bid History Table
        JPanel historyPanel = new JPanel(new BorderLayout(4, 4));
        historyPanel.setBackground(PANEL_BG);
        historyPanel.setBorder(new EmptyBorder(10, 12, 10, 12));
        JLabel histHeader = new JLabel("Bid History (Selected Lot)");
        histHeader.setForeground(TEXT_LIGHT);
        histHeader.setFont(new Font("SansSerif", Font.BOLD, 13));
        historyPanel.add(histHeader, BorderLayout.NORTH);

        historyTableModel = new DefaultTableModel(new String[]{"Time", "Bidder", "Amount (Rp)"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }
        };
        JTable historyTable = new JTable(historyTableModel);
        historyTable.setFillsViewportHeight(true);
        historyTable.setRowHeight(22);
        historyPanel.add(new JScrollPane(historyTable), BorderLayout.CENTER);
        centerPanel.add(historyPanel, BorderLayout.CENTER);

        // Right Panel: Online Users + Live Chat
        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setPreferredSize(new Dimension(300, 0));
        rightPanel.setOpaque(false);

        JPanel usersPanel = new JPanel(new BorderLayout(4, 4));
        usersPanel.setBackground(PANEL_BG);
        usersPanel.setBorder(new EmptyBorder(8, 10, 8, 10));
        usersPanel.setPreferredSize(new Dimension(0, 140));
        JLabel usersHeader = new JLabel("Online Users");
        usersHeader.setForeground(TEXT_LIGHT);
        usersHeader.setFont(new Font("SansSerif", Font.BOLD, 13));
        usersPanel.add(usersHeader, BorderLayout.NORTH);

        onlineUsersModel = new DefaultListModel<>();
        JList<String> onlineUsersList = new JList<>(onlineUsersModel);
        onlineUsersList.setBackground(BG_DARK);
        onlineUsersList.setForeground(SUCCESS);
        usersPanel.add(new JScrollPane(onlineUsersList), BorderLayout.CENTER);
        rightPanel.add(usersPanel, BorderLayout.NORTH);

        JPanel chatPanel = new JPanel(new BorderLayout(6, 6));
        chatPanel.setBackground(PANEL_BG);
        chatPanel.setBorder(new EmptyBorder(8, 10, 8, 10));
        JLabel chatHeader = new JLabel("Live Auction Chat");
        chatHeader.setForeground(TEXT_LIGHT);
        chatHeader.setFont(new Font("SansSerif", Font.BOLD, 13));
        chatPanel.add(chatHeader, BorderLayout.NORTH);

        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setBackground(BG_DARK);
        chatArea.setForeground(TEXT_LIGHT);
        chatArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
        chatPanel.add(new JScrollPane(chatArea), BorderLayout.CENTER);

        JPanel chatInputRow = new JPanel(new BorderLayout(6, 0));
        chatInputRow.setOpaque(false);
        chatInput = new JTextField();
        sendChatBtn = new JButton("Send");
        chatInput.addActionListener(e -> submitChat());
        sendChatBtn.addActionListener(e -> submitChat());
        chatInputRow.add(chatInput, BorderLayout.CENTER);
        chatInputRow.add(sendChatBtn, BorderLayout.EAST);
        chatPanel.add(chatInputRow, BorderLayout.SOUTH);

        rightPanel.add(chatPanel, BorderLayout.CENTER);

        JSplitPane centerRight = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, centerPanel, rightPanel);
        centerRight.setResizeWeight(0.68);
        centerRight.setBorder(null);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, centerRight);
        mainSplit.setResizeWeight(0.22);
        mainSplit.setBorder(null);

        root.add(mainSplit, BorderLayout.CENTER);
        setControlsEnabled(false);
    }

    private JLabel makeStatLabel(String text, Color color, int size) {
        JLabel lbl = new JLabel(text);
        lbl.setForeground(color);
        lbl.setFont(new Font("SansSerif", Font.BOLD, size));
        return lbl;
    }

    private void setControlsEnabled(boolean enabled) {
        bidPlus50Btn.setEnabled(enabled);
        bidPlus100Btn.setEnabled(enabled);
        customBidField.setEnabled(enabled);
        placeBidBtn.setEnabled(enabled);
        createAuctionBtn.setEnabled(enabled);
        chatInput.setEnabled(enabled);
        sendChatBtn.setEnabled(enabled);
    }

    public void showLoginDialog() {
        JTextField hostField = new JTextField(lastHost, 14);
        JTextField portField = new JTextField(String.valueOf(lastPort), 6);
        JTextField userField = new JTextField(currentUser == null ? "" : currentUser, 14);
        JPasswordField passField = new JPasswordField(14);

        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0; gbc.gridy = 0; panel.add(new JLabel("Server IP:"), gbc);
        gbc.gridx = 1; panel.add(hostField, gbc);
        gbc.gridx = 0; gbc.gridy = 1; panel.add(new JLabel("Port:"), gbc);
        gbc.gridx = 1; panel.add(portField, gbc);
        gbc.gridx = 0; gbc.gridy = 2; panel.add(new JLabel("Username:"), gbc);
        gbc.gridx = 1; panel.add(userField, gbc);
        gbc.gridx = 0; gbc.gridy = 3; panel.add(new JLabel("Password:"), gbc);
        gbc.gridx = 1; panel.add(passField, gbc);

        String[] options = {"Login", "Register", "Cancel"};
        int choice = JOptionPane.showOptionDialog(this, panel, "Connect to BidHub Server",
                JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);

        if (choice == 2 || choice == JOptionPane.CLOSED_OPTION) {
            if (!client.isConnected() && currentUser == null) System.exit(0);
            return;
        }

        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Invalid port number.", "Input Error", JOptionPane.ERROR_MESSAGE);
            showLoginDialog();
            return;
        }
        String user = userField.getText().trim();
        String pass = new String(passField.getPassword());

        lastHost = host;
        lastPort = port;

        try {
            client.connect(host, port);
            if (choice == 0) {
                client.login(user, pass);
            } else {
                client.register(user, pass);
            }
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this,
                    "Cannot connect to server at " + host + ":" + port + "\nReason: " + ex.getMessage(),
                    "Connection Error (Server Down)", JOptionPane.ERROR_MESSAGE);
            onServerDisconnected("Server unreachable at " + host + ":" + port);
        }
    }

    private void showCreateAuctionDialog() {
        JTextField titleField = new JTextField(18);
        JTextField descField = new JTextField(18);
        JTextField priceField = new JTextField("500000", 10);
        JTextField durField = new JTextField("180", 6);

        JPanel p = new JPanel(new GridLayout(4, 2, 6, 6));
        p.add(new JLabel("Item Title:")); p.add(titleField);
        p.add(new JLabel("Description:")); p.add(descField);
        p.add(new JLabel("Starting Price (Rp):")); p.add(priceField);
        p.add(new JLabel("Duration (seconds):")); p.add(durField);

        int res = JOptionPane.showConfirmDialog(this, p, "Create New Auction Lot",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res == JOptionPane.OK_OPTION) {
            try {
                long price = Long.parseLong(priceField.getText().trim());
                int dur = Integer.parseInt(durField.getText().trim());
                client.createAuction(titleField.getText().trim(), descField.getText().trim(), price, dur);
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Price and duration must be valid numbers.",
                        "Validation Error", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    private void quickBid(long increment) {
        AuctionItem item = auctions.get(selectedAuctionId);
        if (item == null) return;
        client.placeBid(item.getId(), (long) item.getCurrentBid() + increment);
    }

    private void submitCustomBid() {
        AuctionItem item = auctions.get(selectedAuctionId);
        if (item == null) return;
        try {
            long amount = Long.parseLong(customBidField.getText().trim().replace(".", "").replace(",", ""));
            client.placeBid(item.getId(), amount);
            customBidField.setText("");
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Enter a valid numeric bid amount.",
                    "Invalid Input", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void submitChat() {
        String text = chatInput.getText().trim();
        if (!text.isEmpty()) {
            client.sendChat(text);
            chatInput.setText("");
        }
    }

    private void tickLocalCountdowns() {
        for (AuctionItem item : auctions.values()) {
            if (item.getStatus() == AuctionItem.Status.OPEN && item.getRemainingSeconds() > 0) {
                item.tickSecond();
            }
        }
        refreshSelectedAuctionView();
    }

    private void refreshAuctionList() {
        int prevId = selectedAuctionId;
        auctionListModel.clear();
        auctionIdOrder.clear();
        int selectIdx = -1;
        int i = 0;
        for (AuctionItem item : auctions.values()) {
            auctionIdOrder.add(item.getId());
            String tag = item.getStatus() == AuctionItem.Status.OPEN ? "[OPEN] " : "[CLOSED] ";
            auctionListModel.addElement(tag + "#" + item.getId() + " " + item.getTitle());
            if (item.getId() == prevId) selectIdx = i;
            i++;
        }
        if (selectIdx >= 0) {
            auctionJList.setSelectedIndex(selectIdx);
        } else if (!auctionIdOrder.isEmpty() && selectedAuctionId == -1) {
            auctionJList.setSelectedIndex(0);
        }
        refreshSelectedAuctionView();
    }

    private void refreshSelectedAuctionView() {
        AuctionItem item = auctions.get(selectedAuctionId);
        if (item == null) return;
        itemTitleLabel.setText("#" + item.getId() + " — " + item.getTitle());
        itemDescLabel.setText(item.getDescription() + " (Seller: " + item.getCreator() + ")");
        currentBidLabel.setText("Current Bid: Rp " + currencyFmt.format((long) item.getCurrentBid()));
        highestBidderLabel.setText("Highest Bidder: " + item.getHighestBidder());
        int sec = item.getRemainingSeconds();
        timerLabel.setText(String.format("Time Left: %02d:%02d", sec / 60, sec % 60));
        lotStatusLabel.setText("Status: " + item.getStatus().name());
        boolean openAndConnected = client.isConnected() && item.getStatus() == AuctionItem.Status.OPEN;
        bidPlus50Btn.setEnabled(openAndConnected);
        bidPlus100Btn.setEnabled(openAndConnected);
        placeBidBtn.setEnabled(openAndConnected);
        customBidField.setEnabled(openAndConnected);
    }

    private void appendChat(String line) {
        chatArea.append(line + "\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
    }

    // ==================== ClientCallback Implementation ====================

    @Override
    public void onConnected(String host, int port) {
        SwingUtilities.invokeLater(() -> {
            statusBadge.setText(" CONNECTED (" + host + ":" + port + ") ");
            statusBadge.setBackground(SUCCESS);
            reconnectBtn.setVisible(false);
        });
    }

    @Override
    public void onAuthSuccess(String action, String username) {
        SwingUtilities.invokeLater(() -> {
            if (Protocol.CMD_REGISTER.equals(action)) {
                JOptionPane.showMessageDialog(this,
                        "Account '" + username + "' registered! Please login now.",
                        "Registration Successful", JOptionPane.INFORMATION_MESSAGE);
                client.disconnectQuietly();
                showLoginDialog();
            } else {
                this.currentUser = username;
                userLabel.setText("Logged in as: " + username);
                setControlsEnabled(true);
                appendChat("[SYSTEM] Welcome to BidHub, " + username + "!");
            }
        });
    }

    @Override
    public void onAuthError(String reason) {
        SwingUtilities.invokeLater(() -> {
            JOptionPane.showMessageDialog(this, reason, "Server Notice", JOptionPane.WARNING_MESSAGE);
            if (currentUser == null) {
                client.disconnectQuietly();
                showLoginDialog();
            }
        });
    }

    @Override
    public void onAuctionUpdate(AuctionItem item) {
        SwingUtilities.invokeLater(() -> {
            auctions.put(item.getId(), item);
            refreshAuctionList();
        });
    }

    @Override
    public void onAuctionClosed(int auctionId, String winner, double finalPrice) {
        SwingUtilities.invokeLater(() -> {
            AuctionItem item = auctions.get(auctionId);
            if (item != null) item.close();
            refreshAuctionList();
            appendChat("[CLOSED] Lot #" + auctionId + " won by " + winner
                    + " for Rp " + currencyFmt.format((long) finalPrice));
        });
    }

    @Override
    public void onBidAccepted(int auctionId, String bidder, double amount, String timestamp) {
        SwingUtilities.invokeLater(() -> {
            appendChat("[" + timestamp + "] BID on Lot #" + auctionId + ": " + bidder
                    + " -> Rp " + currencyFmt.format((long) amount));
            if (auctionId == selectedAuctionId) {
                historyTableModel.insertRow(0, new Object[]{timestamp, bidder, currencyFmt.format((long) amount)});
            }
        });
    }

    @Override
    public void onBidRejected(int auctionId, String reason) {
        SwingUtilities.invokeLater(() ->
                JOptionPane.showMessageDialog(this, reason, "Bid Rejected", JOptionPane.WARNING_MESSAGE));
    }

    @Override
    public void onBidHistoryReceived(int auctionId, List<BidRecord> records) {
        SwingUtilities.invokeLater(() -> {
            if (auctionId != selectedAuctionId) return;
            historyTableModel.setRowCount(0);
            for (BidRecord r : records) {
                historyTableModel.addRow(new Object[]{
                        r.getTimestamp(), r.getBidder(), currencyFmt.format((long) r.getAmount())
                });
            }
        });
    }

    @Override
    public void onChatMessage(String timestamp, String sender, String message) {
        SwingUtilities.invokeLater(() -> appendChat("[" + timestamp + "] " + sender + ": " + message));
    }

    @Override
    public void onUserListUpdated(List<String> users) {
        SwingUtilities.invokeLater(() -> {
            onlineUsersModel.clear();
            for (String u : users) onlineUsersModel.addElement("• " + u);
        });
    }

    @Override
    public void onSystemMessage(String message) {
        SwingUtilities.invokeLater(() -> appendChat("[SYSTEM] " + message));
    }

    @Override
    public void onServerDisconnected(String reason) {
        SwingUtilities.invokeLater(() -> {
            statusBadge.setText(" SERVER DOWN / DISCONNECTED ");
            statusBadge.setBackground(DANGER);
            reconnectBtn.setVisible(true);
            setControlsEnabled(false);
            appendChat("[ALERT] " + reason);
            JOptionPane.showMessageDialog(this,
                    "Connection to BidHub Server was lost.\n" + reason
                            + "\nClick 'Reconnect' once the server is back online.",
                    "Server Down Detected", JOptionPane.ERROR_MESSAGE);
        });
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        SwingUtilities.invokeLater(() -> {
            BidHubGUI gui = new BidHubGUI();
            gui.setVisible(true);
            gui.showLoginDialog();
        });
    }
}
