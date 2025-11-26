package LoggerBasic;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

// -----------------
// --- Enums and Data Classes ---
// -----------------

/**
 * Defines the severity levels for log messages.
 * The order is important, from least severe to most severe.
 */
enum LogLevel {
    DEBUG,
    INFO,
    WARNING,
    ERROR,
    FATAL
}

/**
 * A simple data class (POJO) to hold all information for a single log event.
 * This object is passed to formatters.
 */
class LogMessage {
    public final LocalDateTime timestamp;
    public final LogLevel level;
    public final String message;
    public final String source;

    public LogMessage(LocalDateTime timestamp, LogLevel level, String message, String source) {
        this.timestamp = timestamp;
        this.level = level;
        this.message = message;
        this.source = source;
    }
}


// -----------------
// --- Interfaces ---
// -----------------

/**
 * Interface for any class that can format a LogMessage into a final string.
 * This allows for different log layouts (e.g., JSON, XML, plain text).
 */
interface IFormatter {
    String format(LogMessage logMessage);
}

/**
 * Interface for any class that can act as a log output destination.
 * This allows for sending logs to various places like the console, files, or a database.
 */
interface IAppender {
    void write(String formattedMessage);
}


// -----------------
// --- Concrete Implementations ---
// -----------------

/**
 * A basic formatter that creates a human-readable, single-line log string.
 * Implements the IFormatter interface.
 * Format: [YYYY-MM-DD HH:MM:SS] [LEVEL] [Source] - Message
 */
class BasicFormatter implements IFormatter {
    private static final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    public String format(LogMessage logMessage) {
        String sourcePart = (logMessage.source != null && !logMessage.source.isEmpty())
            ? "[" + logMessage.source + "] "
            : "";
        
        return String.format("[%s] [%s] %s- %s",
            logMessage.timestamp.format(dtf),
            logMessage.level.name(),
            sourcePart,
            logMessage.message
        );
    }
}

/**
 * An appender that writes the formatted log message to the standard console output.
 * Implements the IAppender interface.
 */
class ConsoleAppender implements IAppender {
    @Override
    public void write(String formattedMessage) {
        System.out.println(formattedMessage);
    }
}


// -----------------
// --- Configuration and Core Logic ---
// -----------------

/**
 * Holds all configuration settings for the logger instance.
 * This object is built and passed to the Logger to initialize it.
 */
class LoggerConfiguration {
    public final LogLevel minLevel;
    public final IFormatter formatter;
    public final List<IAppender> appenders;

    public LoggerConfiguration(LogLevel minLevel, IFormatter formatter, List<IAppender> appenders) {
        this.minLevel = minLevel;
        this.formatter = formatter;
        this.appenders = appenders;
        
        if (appenders == null || appenders.isEmpty()) {
            throw new IllegalArgumentException("At least one appender is required.");
        }
        if (formatter == null) {
            throw new IllegalArgumentException("A formatter is required.");
        }
    }
}

/**
 * The core Logger class, implemented as a Singleton.
 * This is the main class the application will interact with to send log messages.
 */
class Logger {
    private static Logger instance;
    private LoggerConfiguration config;

    // Private constructor to prevent direct instantiation.
    private Logger() {}

    /**
     * Configures the logger instance. This must be called once before using the logger.
     * @param config The configuration object.
     */
    public void configure(LoggerConfiguration config) {
        this.config = config;
    }

    /**
     * Provides global access to the Singleton instance of the Logger.
     * @return The single instance of the Logger.
     */
    public static synchronized Logger getInstance() {
        if (instance == null) {
            instance = new Logger();
        }
        return instance;
    }

    /**
     * The primary logging method. It checks the level, formats the message,
     * and sends it to all configured appenders.
     * @param level The severity level of the message.
     * @param message The main text of the log.
     * @param source The source of the log (e.g., class name), can be null.
     */
    public void log(LogLevel level, String message, String source) {
        if (config == null) {
            System.err.println("Logger is not configured. Please call Logger.getInstance().configure() first.");
            return;
        }

        // Only log messages that are at or above the configured minimum level.
        if (level.ordinal() >= config.minLevel.ordinal()) {
            LogMessage logMessage = new LogMessage(LocalDateTime.now(), level, message, source);
            String formattedMessage = config.formatter.format(logMessage);
            
            for (IAppender appender : config.appenders) {
                appender.write(formattedMessage);
            }
        }
    }

    // --- Convenience Methods ---
    public void debug(String message, String source) { log(LogLevel.DEBUG, message, source); }
    public void info(String message, String source) { log(LogLevel.INFO, message, source); }
    public void warn(String message, String source) { log(LogLevel.WARNING, message, source); }
    public void error(String message, String source) { log(LogLevel.ERROR, message, source); }
    public void fatal(String message, String source) { log(LogLevel.FATAL, message, source); }
    
    public void debug(String message) { log(LogLevel.DEBUG, message, null); }
    public void info(String message) { log(LogLevel.INFO, message, null); }
    public void warn(String message) { log(LogLevel.WARNING, message, null); }
    public void error(String message) { log(LogLevel.ERROR, message, null); }
    public void fatal(String message) { log(LogLevel.FATAL, message, null); }
}


// -----------------
// --- Main Application Class to Demonstrate Usage ---
// -----------------

public class LoggerBasic {
    public static void main(String[] args) {
        System.out.println("--- Starting Logger Demo ---");

        // 1. Create a list of appenders (destinations).
        List<IAppender> appenders = new ArrayList<>();
        appenders.add(new ConsoleAppender());
        // To add more appenders (e.g., FileAppender), you would just add them here.
        // appenders.add(new FileAppender("app.log"));

        // 2. Create a configuration object.
        // We will only log messages that are INFO level or higher.
        LoggerConfiguration config = new LoggerConfiguration(
            LogLevel.INFO,          // Minimum level to log
            new BasicFormatter(),   // How to format the logs
            appenders               // Where to send the logs
        );

        // 3. Get the logger instance and apply the configuration.
        Logger logger = Logger.getInstance();
        logger.configure(config);

        // 4. Use the logger throughout your application.
        System.out.println("\nLogging messages (min level is INFO):");
        logger.debug("This is a debug message. It should NOT appear.");
        logger.info("User logged in successfully.", "AuthService");
        logger.info("Application startup complete.");
        logger.warn("Configuration file not found, using default settings.", "ConfigLoader");
        logger.error("Failed to connect to the database.", "DatabaseConnector");
        logger.fatal("Critical system failure. Application cannot continue.", "MainThread");

        System.out.println("\n--- Logger Demo Finished ---");
    }
}
