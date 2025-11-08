import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.rmi.Naming;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public class BankClient extends JFrame {
    private IBankService service;
    private String currentUser;
    private String currentServerHost = "localhost";
    private int currentServerPort = 1099; 
    // GUI Components
    private CardLayout cardLayout = new CardLayout();
    private JPanel mainPanel = new JPanel(cardLayout);
    private JTextField txtUser = new JTextField(15);
    private JPasswordField txtPass = new JPasswordField(15);
    private JTextField txtHost = new JTextField("localhost", 10);
    private JTextField txtPort = new JTextField("1099", 5);
    private JLabel lblBalance = new JLabel("Số dư: ---");

    public BankClient() {
        super("Hệ thống Ngân hàng RMI");
        setSize(400, 300);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        initLoginPanel();
        initHomePanel();

        add(mainPanel);
        
        // Xử lý khi tắt app thì tự logout
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                doLogout();
            }
        });
    }

    private void initLoginPanel() {
        JPanel panel = new JPanel(new GridLayout(5, 2, 5, 5));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        panel.add(new JLabel("Server Host:")); panel.add(txtHost);
        panel.add(new JLabel("Server Port:")); panel.add(txtPort);
        panel.add(new JLabel("Username:")); panel.add(txtUser);
        panel.add(new JLabel("Password:")); panel.add(txtPass);

        JButton btnLogin = new JButton("Đăng nhập");
        JButton btnReg = new JButton("Đăng ký");

        btnLogin.addActionListener(e -> actionLogin());
        btnReg.addActionListener(e -> actionRegister());

        panel.add(btnLogin); panel.add(btnReg);
        mainPanel.add(panel, "LOGIN");
    }

    private void initHomePanel() {
        JPanel panel = new JPanel(new BorderLayout());
        
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(lblBalance);
        JButton btnRefresh = new JButton("Làm mới");
        btnRefresh.addActionListener(e -> updateBalance());
        top.add(btnRefresh);

        JButton btnLogout = new JButton("Đăng xuất");
        btnLogout.addActionListener(e -> {
            doLogout();
            cardLayout.show(mainPanel, "LOGIN");
        });
        top.add(btnLogout);

        JPanel center = new JPanel(new GridLayout(4, 2, 5, 5));
        center.setBorder(BorderFactory.createTitledBorder("Chuyển khoản"));
        JTextField txtToUser = new JTextField();
        JTextField txtToIp = new JTextField("localhost");
        JTextField txtToPort = new JTextField("1100"); // Mặc định chuyển sang Server B
        JTextField txtAmount = new JTextField();

        center.add(new JLabel("Người nhận:")); center.add(txtToUser);
        center.add(new JLabel("IP Ngân hàng nhận:")); center.add(txtToIp);
        center.add(new JLabel("Port Ngân hàng nhận:")); center.add(txtToPort);
        center.add(new JLabel("Số tiền:")); center.add(txtAmount);

        JButton btnTransfer = new JButton("Gửi tiền");
        btnTransfer.addActionListener(e -> {
            try {
                String msg = service.transfer(currentUser, txtToUser.getText(),
                        txtToIp.getText(), Integer.parseInt(txtToPort.getText()),
                        Double.parseDouble(txtAmount.getText()));
                JOptionPane.showMessageDialog(this, msg);
                updateBalance();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Lỗi: " + ex.getMessage());
            }
        });

        panel.add(top, BorderLayout.NORTH);
        panel.add(center, BorderLayout.CENTER);
        panel.add(btnTransfer, BorderLayout.SOUTH);

        mainPanel.add(panel, "HOME");
    }

    private void connectToServer() throws Exception {
        currentServerHost = txtHost.getText();
        currentServerPort = Integer.parseInt(txtPort.getText());
        String url = "rmi://" + currentServerHost + ":" + currentServerPort + "/BankService";
        service = (IBankService) Naming.lookup(url);
    }

    private void actionLogin() {
        try {
            connectToServer();
            if (service.login(txtUser.getText(), new String(txtPass.getPassword()))) {
                currentUser = txtUser.getText();
                cardLayout.show(mainPanel, "HOME");
                updateBalance();
            } else {
                JOptionPane.showMessageDialog(this, "Đăng nhập thất bại! (Sai pass hoặc user đang online nơi khác)");
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Lỗi kết nối Server: " + e.getMessage());
        }
    }

    private void actionRegister() {
        try {
            connectToServer();
            if (service.register(txtUser.getText(), new String(txtPass.getPassword()))) {
                JOptionPane.showMessageDialog(this, "Đăng ký thành công!");
            } else {
                JOptionPane.showMessageDialog(this, "Đăng ký thất bại (User tồn tại?)");
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Lỗi: " + e.getMessage());
        }
    }

    private void updateBalance() {
        try {
            double bal = service.getBalance(currentUser);
            lblBalance.setText("Xin chào " + currentUser + " | Số dư: " + String.format("%,.0f", bal) + " VNĐ");
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void doLogout() {
        if (currentUser != null && service != null) {
            try { service.logout(currentUser); } catch (Exception e) {}
            currentUser = null;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new BankClient().setVisible(true));
    }
}