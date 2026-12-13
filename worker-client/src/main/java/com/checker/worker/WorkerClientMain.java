package com.checker.worker;

import com.checker.shared.dto.LoginResponse;
import com.checker.shared.dto.WorkerTelemetryDTO;
import com.checker.shared.rmi.ServerRemoteInterface;
import com.checker.worker.rmi.WorkerCallbackImpl;
import com.checker.worker.service.UrlAnalyzerService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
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
import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.rmi.NoSuchObjectException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class WorkerClientMain extends JFrame {

    private static final String RMI_BIND_NAME = "UptimeRmiServer";
    private static final int HEARTBEAT_INTERVAL_SECONDS = 10;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JTextField serverIpField = new JTextField("127.0.0.1", 14);
    private final JTextField portField = new JTextField("1099", 6);
    private final JTextField callbackPortField = new JTextField("1101", 6);
    private final JTextField usernameField = new JTextField("worker1", 12);
    private final JPasswordField passwordField = new JPasswordField("123456", 12);

    private final JButton connectBtn = new JButton("Kết nối & Đăng ký Callback");
    private final JButton disconnectBtn = new JButton("Ngắt kết nối");
    private final JButton clearLogBtn = new JButton("Xóa log");

    private final JLabel statusValueLabel = new JLabel("Chưa kết nối");
    private final JLabel workerIdValueLabel = new JLabel("-");
    private final JLabel nodeNameValueLabel = new JLabel("-");

    private final JTextArea logArea = new JTextArea();

    private final UrlAnalyzerService analyzerService = new UrlAnalyzerService();

    private volatile ServerRemoteInterface serverStub;
    private volatile WorkerCallbackImpl callbackImpl;
    private volatile ScheduledExecutorService heartbeatScheduler;
    private volatile int currentWorkerId = -1;
    private volatile boolean connected = false;

    public WorkerClientMain() {
        super("Distributed Uptime & SEO Checker — RMI Worker Node");
        initUi();
        initListeners();
    }

    private void initUi() {
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(780, 560));
        setSize(860, 620);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(new EmptyBorder(14, 14, 14, 14));
        root.setBackground(new Color(241, 245, 249));
        setContentPane(root);

        // ---------- TOP CONTAINER: FORM + STATUS ----------
        JPanel topPanel = new JPanel(new BorderLayout(10, 10));
        topPanel.setOpaque(false);

        // Connection Form Panel
        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBackground(Color.WHITE);
        formPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(new Color(203, 213, 225)),
                        "Cấu hình kết nối RMI Server",
                        TitledBorder.LEFT,
                        TitledBorder.TOP,
                        new Font("SansSerif", Font.BOLD, 12),
                        new Color(30, 41, 59)
                ),
                new EmptyBorder(8, 10, 10, 10)
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 6, 4, 6);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Row 0: Server IP, RMI Port & Callback Port
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0;
        formPanel.add(new JLabel("Server IP:"), gbc);
        gbc.gridx = 1; gbc.weightx = 0.45;
        formPanel.add(serverIpField, gbc);

        gbc.gridx = 2; gbc.weightx = 0;
        formPanel.add(new JLabel("RMI Port:"), gbc);
        gbc.gridx = 3; gbc.weightx = 0.2;
        formPanel.add(portField, gbc);

        gbc.gridx = 4; gbc.weightx = 0;
        formPanel.add(new JLabel("Callback Port:"), gbc);
        gbc.gridx = 5; gbc.weightx = 0.2;
        formPanel.add(callbackPortField, gbc);

        // Row 1: Username & Password
        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0;
        formPanel.add(new JLabel("Username:"), gbc);
        gbc.gridx = 1; gbc.weightx = 0.45;
        formPanel.add(usernameField, gbc);

        gbc.gridx = 2; gbc.weightx = 0;
        formPanel.add(new JLabel("Password:"), gbc);
        gbc.gridx = 3; gbc.gridwidth = 3; gbc.weightx = 0.4;
        formPanel.add(passwordField, gbc);
        gbc.gridwidth = 1;

        // Row 2: Action buttons
        JPanel buttonBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttonBar.setOpaque(false);

        connectBtn.setUI(new javax.swing.plaf.basic.BasicButtonUI());
        connectBtn.setBackground(new Color(37, 99, 235));
        connectBtn.setForeground(Color.WHITE);
        connectBtn.setOpaque(true);
        connectBtn.setBorder(new EmptyBorder(7, 14, 7, 14));
        connectBtn.setFocusPainted(false);
        connectBtn.setFont(new Font("SansSerif", Font.BOLD, 12));

        disconnectBtn.setUI(new javax.swing.plaf.basic.BasicButtonUI());
        disconnectBtn.setBackground(new Color(220, 38, 38));
        disconnectBtn.setForeground(Color.WHITE);
        disconnectBtn.setOpaque(true);
        disconnectBtn.setBorder(new EmptyBorder(7, 14, 7, 14));
        disconnectBtn.setFocusPainted(false);
        disconnectBtn.setFont(new Font("SansSerif", Font.BOLD, 12));
        disconnectBtn.setEnabled(false);

        clearLogBtn.setFocusPainted(false);

        buttonBar.add(connectBtn);
        buttonBar.add(disconnectBtn);
        buttonBar.add(clearLogBtn);

        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 6; gbc.weightx = 1.0;
        gbc.insets = new Insets(10, 6, 2, 6);
        formPanel.add(buttonBar, gbc);

        topPanel.add(formPanel, BorderLayout.CENTER);

        // Status Info Panel
        JPanel statusPanel = new JPanel(new GridLayout(1, 3, 12, 0));
        statusPanel.setOpaque(false);

        statusValueLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        statusValueLabel.setForeground(new Color(180, 83, 9));

        workerIdValueLabel.setFont(new Font("Monospaced", Font.BOLD, 14));
        workerIdValueLabel.setForeground(new Color(15, 23, 42));

        nodeNameValueLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        nodeNameValueLabel.setForeground(new Color(15, 23, 42));

        statusPanel.add(createInfoCard("Trạng thái kết nối", statusValueLabel));
        statusPanel.add(createInfoCard("Worker ID", workerIdValueLabel));
        statusPanel.add(createInfoCard("Node Name", nodeNameValueLabel));

        topPanel.add(statusPanel, BorderLayout.SOUTH);
        root.add(topPanel, BorderLayout.NORTH);

        // ---------- CENTER: LOG CONSOLE ----------
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
        logArea.setBackground(new Color(15, 23, 42));
        logArea.setForeground(new Color(226, 232, 240));
        logArea.setCaretColor(Color.WHITE);
        logArea.setBorder(new EmptyBorder(8, 10, 8, 10));

        JScrollPane scrollPane = new JScrollPane(logArea);
        scrollPane.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(203, 213, 225)),
                "Nhật ký hoạt động Worker (RMI Callback & Scan Log)",
                TitledBorder.LEFT,
                TitledBorder.TOP,
                new Font("SansSerif", Font.BOLD, 12),
                new Color(30, 41, 59)
        ));
        root.add(scrollPane, BorderLayout.CENTER);

        appendLog("Worker Client sẵn sàng. Nhập thông tin RMI Server và nhấn 'Kết nối & Đăng ký Callback'.");
    }

    private JPanel createInfoCard(String title, JLabel valueLabel) {
        JPanel card = new JPanel(new BorderLayout(4, 4));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(203, 213, 225)),
                new EmptyBorder(8, 12, 8, 12)
        ));

        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        titleLabel.setForeground(new Color(100, 116, 139));

        card.add(titleLabel, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    private void initListeners() {
        connectBtn.addActionListener(e -> connectToServer());
        disconnectBtn.addActionListener(e -> disconnectFromServer(true));
        clearLogBtn.addActionListener(e -> logArea.setText(""));

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (connected) {
                    disconnectFromServer(false);
                }
                dispose();
                System.exit(0);
            }
        });
    }

    private void connectToServer() {
        String host = serverIpField.getText().trim();
        String portText = portField.getText().trim();
        String callbackPortText = callbackPortField.getText().trim();
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());

        if (host.isEmpty() || portText.isEmpty() || callbackPortText.isEmpty() || username.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Vui lòng nhập đầy đủ Server IP, RMI Port, Callback Port và Username.",
                    "Thiếu thông tin",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        int port;
        int callbackPort;
        try {
            port = Integer.parseInt(portText);
            callbackPort = Integer.parseInt(callbackPortText);
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "Port không hợp lệ.",
                    "Lỗi định dạng",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        setFormControlsEnabled(false);
        connectBtn.setEnabled(false);
        appendLog("Đang kết nối tới RMI Registry " + host + ":" + port
                + " (Callback cố định cổng " + callbackPort + ")...");

        new Thread(() -> {
            WorkerCallbackImpl tempCallback = null;
            try {
                Registry registry = LocateRegistry.getRegistry(host, port);
                ServerRemoteInterface stub = (ServerRemoteInterface) registry.lookup(RMI_BIND_NAME);

                tempCallback = new WorkerCallbackImpl(
                        callbackPort, stub, analyzerService, this::appendLog, this::handleAdminDisconnect);
                LoginResponse response = stub.loginAndRegister(username, password, tempCallback);

                if (response == null || !response.isSuccess()) {
                    String msg = (response == null) ? "Không nhận được phản hồi từ Server" : response.getMessage();
                    appendLog("[FAILED] Đăng nhập thất bại: " + msg);
                    cleanupCallback(tempCallback);
                    SwingUtilities.invokeLater(() -> {
                        setFormControlsEnabled(true);
                        connectBtn.setEnabled(true);
                        JOptionPane.showMessageDialog(this,
                                "Đăng nhập thất bại: " + msg,
                                "Lỗi xác thực",
                                JOptionPane.ERROR_MESSAGE);
                    });
                    return;
                }

                tempCallback.setWorkerId(response.getWorkerId());
                this.serverStub = stub;
                this.callbackImpl = tempCallback;
                this.currentWorkerId = response.getWorkerId();
                this.connected = true;

                startHeartbeat(response.getWorkerId());

                appendLog("[ONLINE] Đăng ký Callback thành công! Worker ID=" + response.getWorkerId()
                        + ", Node=" + response.getNodeName() + ". Bắt đầu gửi heartbeat mỗi "
                        + HEARTBEAT_INTERVAL_SECONDS + " giây.");

                SwingUtilities.invokeLater(() -> {
                    statusValueLabel.setText("Đã kết nối (Online)");
                    statusValueLabel.setForeground(new Color(22, 163, 74));
                    workerIdValueLabel.setText("#" + response.getWorkerId());
                    nodeNameValueLabel.setText(response.getNodeName());
                    disconnectBtn.setEnabled(true);
                });
            } catch (Exception ex) {
                appendLog("[ERROR] Không thể kết nối RMI Server: " + ex.getMessage());
                cleanupCallback(tempCallback);
                SwingUtilities.invokeLater(() -> {
                    setFormControlsEnabled(true);
                    connectBtn.setEnabled(true);
                    JOptionPane.showMessageDialog(this,
                            "Không thể kết nối RMI Server:\n" + ex.getMessage(),
                            "Lỗi kết nối",
                            JOptionPane.ERROR_MESSAGE);
                });
            }
        }, "rmi-connect-thread").start();
    }

    private void startHeartbeat(int workerId) {
        stopHeartbeat();
        heartbeatScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "worker-heartbeat");
            t.setDaemon(true);
            return t;
        });
        heartbeatScheduler.scheduleAtFixedRate(() -> {
            if (!connected || serverStub == null) {
                return;
            }
            try {
                WorkerTelemetryDTO telemetry = collectTelemetry();
                serverStub.heartbeat(workerId, telemetry);
            } catch (Exception ex) {
                appendLog("[WARN] Gửi heartbeat thất bại (mất kết nối Server): " + ex.getMessage());
                SwingUtilities.invokeLater(() -> {
                    statusValueLabel.setText("Mất kết nối Server");
                    statusValueLabel.setForeground(new Color(220, 38, 38));
                });
            }
        }, HEARTBEAT_INTERVAL_SECONDS, HEARTBEAT_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    private WorkerTelemetryDTO collectTelemetry() {
        double cpuPercent = 0.0;
        OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        if (osBean instanceof com.sun.management.OperatingSystemMXBean sunOsBean) {
            double cpuLoad = sunOsBean.getCpuLoad();
            if (cpuLoad < 0) {
                cpuLoad = sunOsBean.getProcessCpuLoad();
            }
            if (cpuLoad >= 0) {
                cpuPercent = Math.round(cpuLoad * 1000.0) / 10.0; // 1 decimal place
            }
        } else {
            double loadAvg = osBean.getSystemLoadAverage();
            if (loadAvg >= 0 && osBean.getAvailableProcessors() > 0) {
                cpuPercent = Math.min(100.0,
                        Math.round((loadAvg / osBean.getAvailableProcessors()) * 1000.0) / 10.0);
            }
        }

        Runtime rt = Runtime.getRuntime();
        long usedRamMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxRamMb = rt.maxMemory() / (1024L * 1024L);

        return new WorkerTelemetryDTO(cpuPercent, usedRamMb, maxRamMb);
    }

    private void handleAdminDisconnect(String reason) {
        connected = false;
        stopHeartbeat();

        WorkerCallbackImpl cb = this.callbackImpl;
        this.serverStub = null;
        this.callbackImpl = null;
        this.currentWorkerId = -1;

        cleanupCallback(cb);

        SwingUtilities.invokeLater(() -> {
            statusValueLabel.setText("Offline (Bị ngắt bởi Admin)");
            statusValueLabel.setForeground(new Color(220, 38, 38));
            workerIdValueLabel.setText("-");
            nodeNameValueLabel.setText("-");
            disconnectBtn.setEnabled(false);
            setFormControlsEnabled(true);
            connectBtn.setEnabled(true);
            JOptionPane.showMessageDialog(
                    this,
                    "Worker đã bị ngắt kết nối từ trang Server!\nLý do: " + reason,
                    "Bị ngắt kết nối bởi Admin",
                    JOptionPane.WARNING_MESSAGE);
        });
    }

    private void stopHeartbeat() {
        if (heartbeatScheduler != null) {
            heartbeatScheduler.shutdownNow();
            heartbeatScheduler = null;
        }
    }

    private void disconnectFromServer(boolean async) {
        Runnable task = () -> {
            connected = false;
            stopHeartbeat();

            ServerRemoteInterface stub = this.serverStub;
            int wid = this.currentWorkerId;
            WorkerCallbackImpl cb = this.callbackImpl;

            this.serverStub = null;
            this.callbackImpl = null;
            this.currentWorkerId = -1;

            // Stop local scanning threads BEFORE calling logout so no duplicate results race with failover
            cleanupCallback(cb);

            if (stub != null && wid > 0) {
                try {
                    stub.logout(wid);
                    appendLog("[OFFLINE] Đã dừng quét và gọi logout(workerId=" + wid + ") tới Server.");
                } catch (Exception ex) {
                    appendLog("[WARN] Lỗi khi gọi logout tới Server: " + ex.getMessage());
                }
            }

            SwingUtilities.invokeLater(() -> {
                statusValueLabel.setText("Chưa kết nối");
                statusValueLabel.setForeground(new Color(180, 83, 9));
                workerIdValueLabel.setText("-");
                nodeNameValueLabel.setText("-");
                disconnectBtn.setEnabled(false);
                setFormControlsEnabled(true);
                connectBtn.setEnabled(true);
            });
        };

        if (async) {
            disconnectBtn.setEnabled(false);
            new Thread(task, "rmi-disconnect-thread").start();
        } else {
            task.run();
        }
    }

    private void cleanupCallback(WorkerCallbackImpl cb) {
        if (cb == null) {
            return;
        }
        try {
            cb.shutdown();
            UnicastRemoteObject.unexportObject(cb, true);
        } catch (NoSuchObjectException ignored) {
            // already unexported
        } catch (Exception ex) {
            appendLog("[WARN] Lỗi khi giải phóng Callback stub: " + ex.getMessage());
        }
    }

    private void setFormControlsEnabled(boolean enabled) {
        serverIpField.setEnabled(enabled);
        portField.setEnabled(enabled);
        callbackPortField.setEnabled(enabled);
        usernameField.setEnabled(enabled);
        passwordField.setEnabled(enabled);
    }

    private void appendLog(String message) {
        String timestamp = LocalTime.now().format(TIME_FMT);
        String line = "[" + timestamp + "] " + message + "\n";
        SwingUtilities.invokeLater(() -> {
            logArea.append(line);
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // fallback to default look and feel
            }
            new WorkerClientMain().setVisible(true);
        });
    }
}
