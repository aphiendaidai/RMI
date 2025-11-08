
import java.rmi.Naming;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class BankServer extends UnicastRemoteObject implements IBankService {
    private String dbUrl;
    private final String DB_USER = "root"; 
    private final String DB_PASS = "";     

    // Cấu hình Server đối tác (để hỏi login và chuyển tiền)
    private String otherServerIp;
    private int otherServerPort;

    // Danh sách online tại server này (RAM)
    private static Set<String> localOnlineUsers = Collections.synchronizedSet(new HashSet<>());

    public BankServer(String dbName, String otherIp, int otherPort) throws RemoteException {
        this.dbUrl = "jdbc:mysql://localhost:3306/" + dbName;
        this.otherServerIp = otherIp;
        this.otherServerPort = otherPort;
    }

    // --- KẾT NỐI DATABASE ---
    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(dbUrl, DB_USER, DB_PASS);
    }

    // ================= XỬ LÝ ĐĂNG NHẬP & SSO (ĐỒNG BỘ) =================
    @Override
    public boolean login(String username, String password) throws RemoteException {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT password FROM accounts WHERE username = ?")) {
            stmt.setString(1, username);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                String dbPass = rs.getString("password");
                if (dbPass.equals(password)) {
                    // Login DB thành công, giờ kiểm tra đồng bộ SSO
                    if (localOnlineUsers.contains(username)) return false; // Đang online máy này
                    if (checkOnlineRemote(username)) return false;         // Đang online máy kia

                    localOnlineUsers.add(username); // Cho phép login
                    System.out.println("User " + username + " logged in.");
                    return true;
                }
            }
        } catch (Exception e) { e.printStackTrace(); }
        return false;
    }

    @Override
    public void logout(String username) throws RemoteException {
        localOnlineUsers.remove(username);
        System.out.println("User " + username + " logged out.");
    }

    @Override
    public boolean isUserOnlineInternal(String username) throws RemoteException {
        // Hàm này để server kia gọi sang hỏi thăm
        return localOnlineUsers.contains(username);
    }

    private boolean checkOnlineRemote(String username) {
        int retries = 3;
        long backoffMs = 300; // tăng dần nếu muốn
        for (int i = 0; i < retries; i++) {
            try {
                System.out.println("[DEBUG] (try " + (i+1) + ") Đang kết nối tới server " + otherServerIp + ":" + otherServerPort);
                Registry reg = LocateRegistry.getRegistry(otherServerIp, otherServerPort);
                IBankService other = (IBankService) reg.lookup("BankService");
                System.out.println("[DEBUG] Gọi isUserOnlineInternal(" + username + ") bên kia...");
                boolean result = other.isUserOnlineInternal(username);
                System.out.println("[DEBUG] isUserOnlineInternal trả về: " + result);
                return result;
            } catch (Exception e) {
                System.out.println("[WARN] Không kết nối được server kia để check SSO (try " + (i+1) + "): " + e);
                // nếu là lần cuối cùng thì in stack trace để debug
                if (i == retries - 1) {
                    e.printStackTrace();
                } else {
                    try { Thread.sleep(backoffMs); } catch (InterruptedException ie) {}
                }
            }
        }
        // Sau retries không kết nối được -> giả sử không online (như trước)
        return false;
    }


    // ================= XỬ LÝ CHUYỂN KHOẢN ĐỒNG BỘ =================
    @Override
    public String transfer(String fromUser, String toUser, String targetIp, int targetPort, double amount) throws RemoteException {
        try {
            // 1. Trừ tiền cục bộ trước
            if (!updateBalance(fromUser, -amount)) {
                return "Số dư không đủ hoặc lỗi DB cục bộ.";
            }

            // 2. Gọi sang server kia để cộng tiền
            try {
                Registry reg = LocateRegistry.getRegistry(targetIp, targetPort);
                IBankService targetServer = (IBankService) reg.lookup("BankService");
                boolean success = targetServer.depositInternal(toUser, amount);

                if (success) return "Chuyển khoản thành công!";
                else {
                    // Remote thất bại -> Hoàn tiền (Rollback thủ công)
                    updateBalance(fromUser, amount);
                    return "Lỗi: Tài khoản nhận không tồn tại bên kia.";
                }
            } catch (Exception e) {
                // Lỗi mạng -> Hoàn tiền
                updateBalance(fromUser, amount);
                return "Lỗi kết nối đến ngân hàng thụ hưởng. Đã hoàn tiền.";
            }
        } catch (Exception e) { return "Lỗi hệ thống: " + e.getMessage(); }
    }

    @Override
    public boolean depositInternal(String toUser, double amount) throws RemoteException {
        // Hàm này được gọi từ xa bởi server khác
        System.out.println("Nhận yêu cầu nạp tiền từ xa cho: " + toUser);
        return updateBalance(toUser, amount);
    }

    private boolean updateBalance(String user, double amountChange) {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement("UPDATE accounts SET balance = balance + ? WHERE username = ?")) {
            // Nếu là trừ tiền, kiểm tra số dư trước (đơn giản hóa ở đây, thực tế cần transaction kỹ hơn)
            if (amountChange < 0) {
                 PreparedStatement check = conn.prepareStatement("SELECT balance FROM accounts WHERE username = ?");
                 check.setString(1, user);
                 ResultSet rs = check.executeQuery();
                 if (rs.next() && rs.getDouble("balance") < Math.abs(amountChange)) return false;
            }
            stmt.setDouble(1, amountChange);
            stmt.setString(2, user);
            return stmt.executeUpdate() > 0;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    // --- CÁC HÀM KHÁC ---
    @Override
    public boolean register(String username, String password) throws RemoteException {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement("INSERT INTO accounts(username, password, balance) VALUES(?,?,0)")) {
            stmt.setString(1, username);
            stmt.setString(2, password);
            return stmt.executeUpdate() > 0;
        } catch (Exception e) { return false; }
    }

    @Override
    public double getBalance(String username) throws RemoteException {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT balance FROM accounts WHERE username = ?")) {
            stmt.setString(1, username);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) return rs.getDouble("balance");
        } catch (Exception e) { e.printStackTrace(); }
        return 0;
    }

    // ================= MAIN ĐỂ CHẠY SERVER =================
    public static void main(String[] args) {
        try {
            // Chạy 2 server trên 2 cửa sổ CMD khác nhau
            // Cú pháp: java BankServer <port> <dbName> <otherServerIP> <otherServerPort>
            
            if (args.length < 4) {
                System.out.println("Dùng: java BankServer [port] [dbName] [otherIp] [otherPort]");
                System.out.println("Ví dụ Server A: java BankServer 1099 bank_a localhost 1100");
                System.out.println("Ví dụ Server B: java BankServer 1100 bank_b localhost 1099");
                return;
            }

            int port = Integer.parseInt(args[0]);
            String dbName = args[1];
            String otherIp = args[2];
            int otherPort = Integer.parseInt(args[3]);

            LocateRegistry.createRegistry(port);
            BankServer server = new BankServer(dbName, otherIp, otherPort);
            Naming.rebind("rmi://localhost:" + port + "/BankService", server);

            System.out.println("Server [" + dbName + "] đang chạy tại port " + port);
            System.out.println("Đối tác của nó là server tại port " + otherPort);

        } catch (Exception e) { e.printStackTrace(); }
    }
}