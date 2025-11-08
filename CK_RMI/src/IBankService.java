
import java.rmi.Remote;
import java.rmi.RemoteException;

public interface IBankService extends Remote {
    // --- Chức năng cho Client ---
    boolean register(String username, String password) throws RemoteException;
    boolean login(String username, String password) throws RemoteException;
    void logout(String username) throws RemoteException;
    double getBalance(String username) throws RemoteException;

    // Chuyển tiền: từ user hiện tại -> đến user kia (ở server mục tiêu)
    String transfer(String fromUser, String toUser, String targetIp, int targetPort, double amount) throws RemoteException;

    // --- Chức năng nội bộ giữa các Server (Client không nên gọi trực tiếp) ---
    // Server khác gọi hàm này để kiểm tra user có online bên này không
    boolean isUserOnlineInternal(String username) throws RemoteException;
    // Server khác gọi hàm này để nạp tiền vào tài khoản bên này
    boolean depositInternal(String toUser, double amount) throws RemoteException;
}