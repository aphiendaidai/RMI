import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class ServerB {
    public static void main(String[] args) {
        try {
            int myPort = 1100;
            String myDB = "bank_b";
            String otherIP = "localhost";
            int otherPort = 1099;

            System.setProperty("java.rmi.server.hostname", "localhost");

            Registry registry = LocateRegistry.createRegistry(myPort);
            System.out.println("Registry created on port " + myPort);

            BankServer server = new BankServer(myDB, otherIP, otherPort);
            registry.rebind("BankService", server);

            System.out.println("Server [bank_b] đang chạy tại localhost:" + myPort);
            System.out.println("Đối tác của nó là server tại " + otherIP + ":" + otherPort);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
