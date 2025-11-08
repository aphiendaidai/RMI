import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class ServerA {
    public static void main(String[] args) {
        try {
            int myPort = 1099;
            String myDB = "bank_a";
            String otherIP = "localhost";
            int otherPort = 1100;

            System.setProperty("java.rmi.server.hostname", "localhost");

            Registry registry = LocateRegistry.createRegistry(myPort);
            System.out.println("Registry created on port " + myPort);

            BankServer server = new BankServer(myDB, otherIP, otherPort);
            registry.rebind("BankService", server);

            System.out.println("Server [bank_a] đang chạy tại localhost:" + myPort);
            System.out.println("Đối tác của nó là server tại " + otherIP + ":" + otherPort);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
