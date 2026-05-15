package Batch;

public class ConsoleLogger implements ILogger {

    @Override
    public void Log(String message) {
        System.out.println(message);
    }

    public static void log(String message) {
        System.out.println(message);
    }
}