package IRCTC;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Main class to run the IRCTC simulation.
 * This class initializes the services and simulates a user's workflow.
 */
public class IRCTC {

    public static void main(String[] args) {
        System.out.println("====== IRCTC System Simulation Start ======\n");

        // 1. Initialization (Dependency Injection)
        // In a real app (e.g., Spring Boot), this is done automatically.
        // Here, we manually create and "inject" dependencies.
        UserRepository userRepository = new InMemoryUserRepository();
        TrainRepository trainRepository = new InMemoryTrainRepository();
        BookingRepository bookingRepository = new InMemoryBookingRepository();
        
        UserService userService = new UserServiceImpl(userRepository);
        TrainSearchService trainSearchService = new TrainSearchServiceImpl(trainRepository);
        BookingService bookingService = new BookingServiceImpl(bookingRepository, trainRepository);
        PnrService pnrService = new PnrServiceImpl(bookingRepository);

        // 2. Load Dummy Data into Repositories
        loadStations(trainRepository);
        loadTrains(trainRepository);

        System.out.println("--- System Initialized with 2 Trains ---");
        System.out.println("Train 12001: Shatabdi (NDLS -> KNP)");
        System.out.println("Train 12951: Rajdhani (NDLS -> BCT)\n");

        // 3. --- User Management Flow ---
        System.out.println("--- 1. User Management ---");
        User user = userService.register("Alice", "alice@example.com", "password123");
        System.out.println("User registered: " + user.getName());
        
        Optional<User> loggedInUser = userService.login("alice@example.com", "password123");
        if (loggedInUser.isPresent()) {
            System.out.println("User login successful: " + loggedInUser.get().getName() + "\n");
        } else {
            System.out.println("Login failed.\n");
            return;
        }

        // 4. --- Train Search Flow ---
        System.out.println("--- 2. Train Search ---");
        String fromStation = "NDLS";
        String toStation = "KNP";
        LocalDate journeyDate = LocalDate.now().plusDays(10);
        
        System.out.println("Searching for trains from " + fromStation + " to " + toStation + "...");
        List<Train> availableTrains = trainSearchService.searchTrains(fromStation, toStation, journeyDate);
        
        if (availableTrains.isEmpty()) {
            System.out.println("No trains found.\n");
        } else {
            System.out.println("Found " + availableTrains.size() + " train(s):");
            availableTrains.forEach(t -> System.out.println("- " + t.getTrainNumber() + " (" + t.getTrainName() + ")"));
            System.out.println();
        }

        // 5. --- Booking Management Flow ---
        System.out.println("--- 3. Booking Management ---");
        Train trainToBook = availableTrains.get(0);
        List<Passenger> passengers = new ArrayList<>();
        passengers.add(new Passenger("Alice", 30, Gender.FEMALE));
        passengers.add(new Passenger("Bob", 32, Gender.MALE));
        
        System.out.println("Booking " + passengers.size() + " tickets on " + trainToBook.getTrainName() + "...");
        Booking booking = bookingService.bookTicket(
            user.getUserId(),
            trainToBook.getTrainNumber(),
            journeyDate,
            fromStation,
            toStation,
            passengers,
            CoachType.CHAIR_CAR
        );
        
        System.out.println("Booking successful!");
        System.out.println("PNR: " + booking.getPnrNumber());
        System.out.println("Status: " + booking.getBookingStatus() + "\n");

        // 6. --- PNR Status Checking ---
        System.out.println("--- 4. PNR Status Check ---");
        Booking pnrStatus = pnrService.getPnrStatus(booking.getPnrNumber());
        System.out.println("Fetching status for PNR " + pnrStatus.getPnrNumber() + ":");
        System.out.println("Train: " + pnrStatus.getTrainNumber());
        System.out.println("From: " + pnrStatus.getFromStation());
        System.out.println("To: " + pnrStatus.getToStation());
        System.out.println("Passengers: " + pnrStatus.getPassengers().size());
        pnrStatus.getPassengers().forEach(p -> {
            System.out.println("- " + p.getName() + " (Seat: " + p.getCoachId() + "-" + p.getSeatNumber() + ")");
        });
        System.out.println();

        // 7. --- Ticket Management (View & Cancel) ---
        System.out.println("--- 5. Ticket Management ---");
        
        // View Booked Tickets
        List<Booking> userBookings = bookingService.viewBookedTickets(user.getUserId());
        System.out.println("Found " + userBookings.size() + " total booking(s) for user " + user.getName());
        
        // Cancel Ticket
        System.out.println("Cancelling PNR " + booking.getPnrNumber() + "...");
        boolean cancelled = bookingService.cancelTicket(booking.getPnrNumber());
        if (cancelled) {
            System.out.println("Ticket cancelled successfully.\n");
        } else {
            System.out.println("Ticket cancellation failed.\n");
        }

        // 8. --- Final PNR Status Check ---
        System.out.println("--- 6. Final PNR Status Check ---");
        Booking finalStatus = pnrService.getPnrStatus(booking.getPnrNumber());
        System.out.println("Status for PNR " + finalStatus.getPnrNumber() + " is now: " + finalStatus.getBookingStatus());
        System.out.println("\n====== IRCTC System Simulation End ======");
    }

    // Helper methods to load dummy data
    private static void loadStations(TrainRepository repo) {
        repo.addStation(new Station("NDLS", "New Delhi"));
        repo.addStation(new Station("KNP", "Kanpur Central"));
        repo.addStation(new Station("BCT", "Mumbai Central"));
        repo.addStation(new Station("KOTA", "Kota Junction"));
    }

    private static void loadTrains(TrainRepository repo) {
        // Train 1: Shatabdi
        List<ScheduleStop> shatabdiRoute = List.of(
            new ScheduleStop("NDLS", null, LocalTime.of(6, 0), 1),
            new ScheduleStop("KNP", LocalTime.of(11, 0), LocalTime.of(11, 5), 1)
        );
        Map<CoachType, Integer> shatabdiCoaches = Map.of(
            CoachType.CHAIR_CAR, 200, 
            CoachType.EXECUTIVE_CHAIR_CAR, 50
        );
        Train shatabdi = new Train("12001", "Shatabdi Express", shatabdiRoute, shatabdiCoaches);
        repo.addTrain(shatabdi);

        // Train 2: Rajdhani
        List<ScheduleStop> rajdhaniRoute = List.of(
            new ScheduleStop("NDLS", null, LocalTime.of(17, 0), 1),
            new ScheduleStop("KOTA", LocalTime.of(22, 0), LocalTime.of(22, 10), 1),
            new ScheduleStop("BCT", LocalTime.of(6, 0), null, 2)
        );
        Map<CoachType, Integer> rajdhaniCoaches = Map.of(
            CoachType.AC_3_TIER, 100, 
            CoachType.AC_2_TIER, 50, 
            CoachType.AC_1_TIER, 25
        );
        Train rajdhani = new Train("12951", "Rajdhani Express", rajdhaniRoute, rajdhaniCoaches);
        repo.addTrain(rajdhani);
    }
}

// ===================================================================
// ENUMS (Data Constants)
// ===================================================================

enum BookingStatus {
    CONFIRMED,
    WAITING_LIST,
    CANCELLED
}

enum CoachType {
    SLEEPER,
    AC_3_TIER,
    AC_2_TIER,
    AC_1_TIER,
    CHAIR_CAR,
    EXECUTIVE_CHAIR_CAR
}

enum Gender {
    MALE,
    FEMALE,
    OTHER
}

// ===================================================================
// MODELS (Data Classes / POJOs)
// ===================================================================

/**
 * Represents a registered user.
 */
class User {
    private String userId;
    private String name;
    private String email;
    private String hashedPassword;

    public User(String name, String email, String password) {
        this.userId = UUID.randomUUID().toString();
        this.name = name;
        this.email = email;
        this.hashedPassword = hashPassword(password); // Simulating hashing
    }

    // Getters
    public String getUserId() { return userId; }
    public String getName() { return name; }
    public String getEmail() { return email; }

    /**
     * Simulates checking a password.
     */
    public boolean checkPassword(String password) {
        return this.hashedPassword.equals(hashPassword(password));
    }

    /**
     * Simulates a one-way hash function.
     */
    private String hashPassword(String password) {
        return "hashed_" + password;
    }
}

/**
 * Represents a railway station.
 */
class Station {
    private String stationCode;
    private String stationName;

    public Station(String stationCode, String stationName) {
        this.stationCode = stationCode;
        this.stationName = stationName;
    }

    // Getters
    public String getStationCode() { return stationCode; }
    public String getStationName() { return stationName; }
}

/**
 * Represents a train and its properties.
 */
class Train {
    private String trainNumber;
    private String trainName;
    private List<ScheduleStop> route;
    private Map<CoachType, Integer> totalSeatsByCoach; // Total seats per coach type

    public Train(String trainNumber, String trainName, List<ScheduleStop> route, Map<CoachType, Integer> seats) {
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.route = route;
        this.totalSeatsByCoach = seats;
    }

    // Getters
    public String getTrainNumber() { return trainNumber; }
    public String getTrainName() { return trainName; }
    public List<ScheduleStop> getRoute() { return route; }
    public int getTotalSeats(CoachType type) {
        return totalSeatsByCoach.getOrDefault(type, 0);
    }

    /**
     * Checks if this train runs between two stations in the correct order.
     */
    public boolean runsBetween(String fromStationCode, String toStationCode) {
        int fromIndex = -1;
        int toIndex = -1;
        for (int i = 0; i < route.size(); i++) {
            String currentCode = route.get(i).getStationCode();
            if (currentCode.equals(fromStationCode)) {
                fromIndex = i;
            } else if (currentCode.equals(toStationCode)) {
                toIndex = i;
            }
        }
        return fromIndex != -1 && toIndex != -1 && fromIndex < toIndex;
    }
}

/**
 * Represents a single stop in a train's schedule.
 */
class ScheduleStop {
    private String stationCode;
    private LocalTime arrivalTime;
    private LocalTime departureTime;
    private int dayNumber;

    public ScheduleStop(String stationCode, LocalTime arrivalTime, LocalTime departureTime, int dayNumber) {
        this.stationCode = stationCode;
        this.arrivalTime = arrivalTime;
        this.departureTime = departureTime;
        this.dayNumber = dayNumber;
    }

    // Getters
    public String getStationCode() { return stationCode; }
    public LocalTime getArrivalTime() { return arrivalTime; }
    public LocalTime getDepartureTime() { return departureTime; }
    public int getDayNumber() { return dayNumber; }
}

/**
 * Represents a ticket booking (a PNR).
 */
class Booking {
    private String pnrNumber;
    private String userId;
    private String trainNumber;
    private LocalDate journeyDate;
    private String fromStation;
    private String toStation;
    private List<Passenger> passengers;
    private BookingStatus bookingStatus;

    public Booking(String userId, String trainNumber, LocalDate journeyDate, String fromStation, String toStation, List<Passenger> passengers) {
        this.pnrNumber = PnrGenerator.generatePNR();
        this.userId = userId;
        this.trainNumber = trainNumber;
        this.journeyDate = journeyDate;
        this.fromStation = fromStation;
        this.toStation = toStation;
        this.passengers = passengers;
        this.bookingStatus = BookingStatus.CONFIRMED; // Default
    }

    // Getters
    public String getPnrNumber() { return pnrNumber; }
    public String getUserId() { return userId; }
    public String getTrainNumber() { return trainNumber; }
    public LocalDate getJourneyDate() { return journeyDate; }
    public String getFromStation() { return fromStation; }
    public String getToStation() { return toStation; }
    public List<Passenger> getPassengers() { return passengers; }
    public BookingStatus getBookingStatus() { return bookingStatus; }

    // Setter
    public void setBookingStatus(BookingStatus bookingStatus) {
        this.bookingStatus = bookingStatus;
    }
}

/**
 * Represents a single passenger on a booking.
 */
class Passenger {
    private String name;
    private int age;
    private Gender gender;
    // These are set after booking confirmation
    private String coachId;
    private int seatNumber;

    public Passenger(String name, int age, Gender gender) {
        this.name = name;
        this.age = age;
        this.gender = gender;
    }

    // Getters
    public String getName() { return name; }
    public int getAge() { return age; }
    public Gender getGender() { return gender; }
    public String getCoachId() { return coachId; }
    public int getSeatNumber() { return seatNumber; }

    // Setters (for seat allocation)
    public void allocateSeat(String coachId, int seatNumber) {
        this.coachId = coachId;
        this.seatNumber = seatNumber;
    }
}


// ===================================================================
// REPOSITORY INTERFACES (Data Abstraction Layer)
// ===================================================================

/**
 * Defines operations for user data persistence.
 */
interface UserRepository {
    void save(User user);
    Optional<User> findByEmail(String email);
    Optional<User> findById(String userId);
}

/**
 * Defines operations for train and station data persistence.
 */
interface TrainRepository {
    void addStation(Station station);
    void addTrain(Train train);
    Optional<Station> findStationByCode(String code);
    Optional<Train> findTrainByNumber(String trainNumber);
    List<Train> findAllTrains();
}

/**
 * Defines operations for booking data persistence.
 */
interface BookingRepository {
    void save(Booking booking);
    Optional<Booking> findByPnr(String pnrNumber);
    List<Booking> findByUserId(String userId);
    List<Booking> findByTrainAndDate(String trainNumber, LocalDate date);
}

// ===================================================================
// REPOSITORY IMPLEMENTATIONS (In-Memory Simulation)
// ===================================================================

/**
 * In-memory implementation of UserRepository.
 */
class InMemoryUserRepository implements UserRepository {
    private final Map<String, User> userById = new HashMap<>();
    private final Map<String, User> userByEmail = new HashMap<>();

    @Override
    public void save(User user) {
        userById.put(user.getUserId(), user);
        userByEmail.put(user.getEmail(), user);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return Optional.ofNullable(userByEmail.get(email));
    }

    @Override
    public Optional<User> findById(String userId) {
        return Optional.ofNullable(userById.get(userId));
    }
}

/**
 * In-memory implementation of TrainRepository.
 */
class InMemoryTrainRepository implements TrainRepository {
    private final Map<String, Station> stationsByCode = new HashMap<>();
    private final Map<String, Train> trainsByNumber = new HashMap<>();

    @Override
    public void addStation(Station station) {
        stationsByCode.put(station.getStationCode(), station);
    }

    @Override
    public void addTrain(Train train) {
        trainsByNumber.put(train.getTrainNumber(), train);
    }

    @Override
    public Optional<Station> findStationByCode(String code) {
        return Optional.ofNullable(stationsByCode.get(code));
    }

    @Override
    public Optional<Train> findTrainByNumber(String trainNumber) {
        return Optional.ofNullable(trainsByNumber.get(trainNumber));
    }

    @Override
    public List<Train> findAllTrains() {
        return new ArrayList<>(trainsByNumber.values());
    }
}

/**
 * In-memory implementation of BookingRepository.
 */
class InMemoryBookingRepository implements BookingRepository {
    private final Map<String, Booking> bookingsByPnr = new HashMap<>();

    @Override
    public void save(Booking booking) {
        bookingsByPnr.put(booking.getPnrNumber(), booking);
    }

    @Override
    public Optional<Booking> findByPnr(String pnrNumber) {
        return Optional.ofNullable(bookingsByPnr.get(pnrNumber));
    }

    @Override
    public List<Booking> findByUserId(String userId) {
        return bookingsByPnr.values().stream()
            .filter(b -> b.getUserId().equals(userId))
            .collect(Collectors.toList());
    }

    @Override
    public List<Booking> findByTrainAndDate(String trainNumber, LocalDate date) {
        return bookingsByPnr.values().stream()
            .filter(b -> b.getTrainNumber().equals(trainNumber) && b.getJourneyDate().equals(date))
            .collect(Collectors.toList());
    }
}


// ===================================================================
// SERVICE INTERFACES (Business Logic Layer)
// ===================================================================

interface UserService {
    User register(String name, String email, String password);
    Optional<User> login(String email, String password);
}

interface TrainSearchService {
    List<Train> searchTrains(String fromStationCode, String toStationCode, LocalDate date);
    // In a real system, this would be much more complex
    int getSeatAvailability(String trainNumber, LocalDate date, CoachType coachType);
}

interface BookingService {
    Booking bookTicket(String userId, String trainNumber, LocalDate journeyDate, String fromStation, String toStation, List<Passenger> passengers, CoachType coachType);
    boolean cancelTicket(String pnrNumber);
    List<Booking> viewBookedTickets(String userId);
}

interface PnrService {
    Booking getPnrStatus(String pnrNumber);
}

// ===================================================================
// SERVICE IMPLEMENTATIONS (Business Logic)
// ===================================================================

class UserServiceImpl implements UserService {
    private final UserRepository userRepository;

    public UserServiceImpl(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public User register(String name, String email, String password) {
        if (userRepository.findByEmail(email).isPresent()) {
            throw new RuntimeException("Email already registered");
        }
        User user = new User(name, email, password);
        userRepository.save(user);
        return user;
    }

    @Override
    public Optional<User> login(String email, String password) {
        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isPresent() && userOpt.get().checkPassword(password)) {
            return userOpt;
        }
        return Optional.empty();
    }
}

class TrainSearchServiceImpl implements TrainSearchService {
    private final TrainRepository trainRepository;
    // A real availability service would be much more complex
    private final BookingRepository bookingRepository; 

    public TrainSearchServiceImpl(TrainRepository trainRepository) {
        this.trainRepository = trainRepository;
        this.bookingRepository = new InMemoryBookingRepository(); // Simplified for this demo
    }

    @Override
    public List<Train> searchTrains(String fromStationCode, String toStationCode, LocalDate date) {
        // 1. Find all trains
        // 2. Filter trains that run on the specified day (omitted for simplicity)
        // 3. Filter trains that have the 'from' and 'to' stations in the correct sequence
        return trainRepository.findAllTrains().stream()
            .filter(train -> train.runsBetween(fromStationCode, toStationCode))
            .collect(Collectors.toList());
    }

    @Override
    public int getSeatAvailability(String trainNumber, LocalDate date, CoachType coachType) {
        // This is a simplified simulation
        Train train = trainRepository.findTrainByNumber(trainNumber)
            .orElseThrow(() -> new RuntimeException("Train not found"));
        
        int totalSeats = train.getTotalSeats(coachType);

        // Find all bookings for this train on this date
        int bookedSeats = bookingRepository.findByTrainAndDate(trainNumber, date).stream()
            .filter(b -> b.getBookingStatus() != BookingStatus.CANCELLED)
            .mapToInt(b -> (int) b.getPassengers().stream()
                 //.filter(p -> p.getCoachType().equals(coachType)) // Passenger model needs CoachType
                 .count()
            ).sum();

        return totalSeats - bookedSeats;
    }
}

class BookingServiceImpl implements BookingService {
    private final BookingRepository bookingRepository;
    private final TrainRepository trainRepository;
    // A real system would have a dedicated seat allocation/inventory service
    private int simpleSeatAllocator = 1; 

    public BookingServiceImpl(BookingRepository bookingRepository, TrainRepository trainRepository) {
        this.bookingRepository = bookingRepository;
        this.trainRepository = trainRepository;
    }

    @Override
    public Booking bookTicket(String userId, String trainNumber, LocalDate journeyDate, String fromStation, String toStation, List<Passenger> passengers, CoachType coachType) {
        
        // 1. Check if train exists
        trainRepository.findTrainByNumber(trainNumber)
            .orElseThrow(() -> new RuntimeException("Train not found"));

        // 2. Check availability (Simplified)
        // In a real system, this would be a complex, transactional check.
        // We will assume seats are available for this simulation.
        
        // 3. Create booking
        Booking booking = new Booking(userId, trainNumber, journeyDate, fromStation, toStation, passengers);
        
        // 4. Allocate seats (Simplified)
        String coachId = coachType.toString().substring(0, 2) + "1"; // e.g., "SL1", "AC1"
        for (Passenger p : passengers) {
            p.allocateSeat(coachId, simpleSeatAllocator++);
        }
        
        booking.setBookingStatus(BookingStatus.CONFIRMED);

        // 5. Save booking
        bookingRepository.save(booking);
        return booking;
    }

    @Override
    public boolean cancelTicket(String pnrNumber) {
        Optional<Booking> bookingOpt = bookingRepository.findByPnr(pnrNumber);
        if (bookingOpt.isEmpty()) {
            throw new RuntimeException("Booking not found");
        }

        Booking booking = bookingOpt.get();
        if (booking.getBookingStatus() == BookingStatus.CANCELLED) {
            throw new RuntimeException("Booking already cancelled");
        }

        booking.setBookingStatus(BookingStatus.CANCELLED);
        bookingRepository.save(booking); // Update the booking in the "database"
        
        // In a real system, this would also trigger a refund
        // and add the seats back to the available inventory.
        
        return true;
    }

    @Override
    public List<Booking> viewBookedTickets(String userId) {
        return bookingRepository.findByUserId(userId).stream()
            .filter(b -> b.getBookingStatus() != BookingStatus.CANCELLED)
            .collect(Collectors.toList());
    }
}

class PnrServiceImpl implements PnrService {
    private final BookingRepository bookingRepository;

    public PnrServiceImpl(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Override
    public Booking getPnrStatus(String pnrNumber) {
        return bookingRepository.findByPnr(pnrNumber)
            .orElseThrow(() -> new RuntimeException("PNR not found"));
    }
}

// =C.
// UTILITY CLASSES
// ===================================================================

/**
 * Utility class to generate a unique PNR.
 */
class PnrGenerator {
    public static String generatePNR() {
        // Generates a 10-digit PNR-like number
        long timestamp = System.currentTimeMillis();
        return String.valueOf(timestamp % 10000000000L);
    }
}

