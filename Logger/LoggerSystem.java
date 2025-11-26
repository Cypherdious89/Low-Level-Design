package Logger;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

// Main class to demonstrate the Logger functionality
public class LoggerSystem {

    public static void main(String[] args) {
        // 1. Create a Formatter
        Formatter simpleFormatter = new SimpleFormatter();

        // 2. Create Appenders
        // ConsoleAppender for console output
        Appender consoleAppender = new ConsoleAppender(simpleFormatter);

        // 3. Create a Configuration
        Configuration config = new Configuration(LogLevel.INFO);
        config.addAppender(consoleAppender);

        // Add a FileAppender for file output.
        // This is in a try-catch block because file operations can fail.
        try {
            Appender fileAppender = new FileAppender(simpleFormatter, "application.log");
            config.addAppender(fileAppender);
            System.out.println("FileAppender configured. Logs will be written to application.log");
        } catch (IOException e) {
            System.err.println("FATAL: Could not create or open log file. " + e.getMessage());
        }

        // 4. Instantiate the Logger
        Logger logger = new Logger(config);

        System.out.println("Logger configured with minimum level: INFO");
        System.out.println("------------------------------------------");

        // 5. Log some initial messages
        logger.info("System startup complete.", "ApplicationCore");
        logger.warn("External API is deprecated. Please update.", null);

        // 6. Demonstrate Thread-Safe Logging
        System.out.println("\n------------------------------------------");
        System.out.println("Starting multi-threaded logging demo...");
        System.out.println("------------------------------------------");

        // Use an ExecutorService to manage a pool of 3 threads
        ExecutorService executor = Executors.newFixedThreadPool(3);

        // Each task will log multiple messages from its own thread
        Runnable loggingTask1 = () -> {
            Logger taskLogger = new Logger(config); // Each thread can have its own logger instance
            for (int i = 0; i < 5; i++) {
                taskLogger.info("Processing record " + i, "Worker-1");
                try { Thread.sleep(10); } catch (InterruptedException e) {}
            }
        };

        Runnable loggingTask2 = () -> {
            Logger taskLogger = new Logger(config);
            for (int i = 0; i < 5; i++) {
                taskLogger.warn("Cache miss for item " + i, "Worker-2");
                try { Thread.sleep(10); } catch (InterruptedException e) {}
            }
        };

        Runnable loggingTask3 = () -> {
            Logger taskLogger = new Logger(config);
            for (int i = 0; i < 5; i++) {
                taskLogger.error("Failed to process event " + i, "Worker-3");
                try { Thread.sleep(10); } catch (InterruptedException e) {}
            }
        };

        // Submit tasks for execution
        executor.submit(loggingTask1);
        executor.submit(loggingTask2);
        executor.submit(loggingTask3);

        // Shutdown the executor gracefully
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
        }

        System.out.println("\nMulti-threaded logging demo finished.");
        System.out.println("Check the console output and the 'application.log' file.");
        System.out.println("You will see that full log lines are never interleaved.");
    }
}

// --- CORE LOGGER COMPONENTS (Interfaces, Enums, Records) ---

enum LogLevel {
    DEBUG(1), INFO(2), WARNING(3), ERROR(4), FATAL(5);
    private final int priority;
    LogLevel(int priority) { this.priority = priority; }
    public int getPriority() { return priority; }
    public boolean isAsSevereAs(LogLevel otherLevel) {
        return this.priority >= otherLevel.getPriority();
    }
}

record LogMessage(LocalDateTime timestamp, LogLevel level, String message, String source) {}

interface Formatter {
    String format(LogMessage logMessage);
}

interface Appender {
    void append(LogMessage logMessage);
}


// --- FORMATTER IMPLEMENTATIONS ---

class SimpleFormatter implements Formatter {
    private static final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    @Override
    public String format(LogMessage logMessage) {
        String sourcePart = (logMessage.source() != null && !logMessage.source().isEmpty())
                ? "[" + logMessage.source() + "] " : "";
        return String.format("[%s] [%-7s] %s%s",
                logMessage.timestamp().format(dtf),
                logMessage.level(),
                sourcePart,
                logMessage.message());
    }
}


// --- APPENDER IMPLEMENTATIONS (THREAD-SAFE) ---

/**
 * Writes formatted log messages to the console.
 * The append method is synchronized to ensure thread-safety.
 */
class ConsoleAppender implements Appender {
    private final Formatter formatter;
    public ConsoleAppender(Formatter formatter) {
        this.formatter = Objects.requireNonNull(formatter);
    }

    @Override
    public synchronized void append(LogMessage logMessage) {
        System.out.println(formatter.format(logMessage));
    }
}

/**
 * Writes formatted log messages to a file.
 * The append method is synchronized to prevent corruption from multiple threads.
 */
class FileAppender implements Appender {
    private final Formatter formatter;
    private final PrintWriter writer;

    public FileAppender(Formatter formatter, String filename) throws IOException {
        this.formatter = Objects.requireNonNull(formatter);
        // 'true' for append mode, auto-flush enabled
        this.writer = new PrintWriter(new FileWriter(filename, true), true);
    }

    @Override
    public synchronized void append(LogMessage logMessage) {
        writer.println(formatter.format(logMessage));
    }
}


// --- CONFIGURATION AND LOGGER (THREAD-SAFE) ---

class Configuration {
    private LogLevel logLevel;
    private final List<Appender> appenders = new ArrayList<>();

    public Configuration(LogLevel logLevel) {
        this.logLevel = Objects.requireNonNull(logLevel);
    }

    public synchronized void addAppender(Appender appender) {
        this.appenders.add(Objects.requireNonNull(appender));
    }

    public LogLevel getLogLevel() { return logLevel; }

    public synchronized void setLogLevel(LogLevel logLevel) {
        this.logLevel = Objects.requireNonNull(logLevel);
    }

    public List<Appender> getAppenders() { return appenders; }
}


class Logger {
    private final Configuration config;
    public Logger(Configuration config) {
        this.config = Objects.requireNonNull(config);
    }

    public void debug(String message) { log(LogLevel.DEBUG, message, null); }
    public void info(String message, String source) { log(LogLevel.INFO, message, source); }
    public void warn(String message, String source) { log(LogLevel.WARNING, message, source); }
    public void error(String message, String source) { log(LogLevel.ERROR, message, source); }
    public void fatal(String message, String source) { log(LogLevel.FATAL, message, source); }

    private void log(LogLevel level, String message, String source) {
        if (level.isAsSevereAs(config.getLogLevel())) {
            LogMessage logMessage = new LogMessage(LocalDateTime.now(), level, message, source);
            for (Appender appender : config.getAppenders()) {
                appender.append(logMessage);
            }
        }
    }
}
