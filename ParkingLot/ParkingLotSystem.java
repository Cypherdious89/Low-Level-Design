package ParkingLot;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// --- Enumerations ---

/**
 * Defines the types of vehicles the parking lot can accommodate.
 */
enum VehicleType {
    CAR,
    BIKE
}

/**
 * Defines the payment status of a parking ticket.
 */
enum PaymentStatus {
    PAID,
    UNPAID
}

// --- Core Classes ---

/**
 * Represents a vehicle that can be parked in the lot.
 */
class Vehicle {
    private final String vehicleNumber;
    private final VehicleType vehicleType;

    public Vehicle(String vehicleNumber, VehicleType vehicleType) {
        this.vehicleNumber = vehicleNumber;
        this.vehicleType = vehicleType;
    }

    public String getVehicleNumber() {
        return vehicleNumber;
    }

    public VehicleType getVehicleType() {
        return vehicleType;
    }

    @Override
    public String toString() {
        return "Vehicle(" + vehicleNumber + ", " + vehicleType + ")";
    }
}

/**
 * Represents a single parking spot in the lot.
 */
class ParkingSpot {
    private final String spotId;
    private final VehicleType spotType;
    private boolean isOccupied;

    public ParkingSpot(String spotId, VehicleType spotType) {
        this.spotId = spotId;
        this.spotType = spotType;
        this.isOccupied = false;
    }

    public String getSpotId() {
        return spotId;
    }

    public VehicleType getSpotType() {
        return spotType;
    }

    public boolean isOccupied() {
        return isOccupied;
    }

    public void occupySpot() {
        this.isOccupied = true;
    }

    public void freeSpot() {
        this.isOccupied = false;
    }

    @Override
    public String toString() {
        String status = isOccupied ? "Occupied" : "Available";
        return "ParkingSpot(" + spotId + ", Type: " + spotType + ", Status: " + status + ")";
    }
}

/**
 * Contains all information about a vehicle's parking session.
 */
class ParkingTicket {
    private final String ticketId;
    private final String vehicleNumber;
    private final String spotId;
    private final LocalDateTime entryTime;
    private LocalDateTime exitTime;
    private PaymentStatus paymentStatus;
    private String paymentToken;

    public ParkingTicket(Vehicle vehicle, ParkingSpot spot) {
        this.ticketId = UUID.randomUUID().toString();
        this.vehicleNumber = vehicle.getVehicleNumber();
        this.spotId = spot.getSpotId();
        this.entryTime = LocalDateTime.now();
        this.paymentStatus = PaymentStatus.UNPAID;
    }

    public void updateExitDetails(String paymentToken) {
        this.exitTime = LocalDateTime.now();
        this.paymentStatus = PaymentStatus.PAID;
        this.paymentToken = paymentToken;
    }
    
    public String getSpotId() {
        return this.spotId;
    }

    public LocalDateTime getEntryTime() {
        return entryTime;
    }

    public LocalDateTime getExitTime() {
        return exitTime;
    }
    
    public long calculateHoursParked() {
        if (entryTime == null || exitTime == null) {
            return 0;
        }
        // Using ChronoUnit to get the difference in hours.
        // For a real system, you'd round up to the next hour.
        // Adding 1 to ensure even a few seconds of parking costs for 1 hour.
        return ChronoUnit.HOURS.between(entryTime, exitTime) + 1;
    }

    @Override
    public String toString() {
        return "Ticket(ID: " + ticketId + ", Vehicle: " + vehicleNumber +
               ", Spot: " + spotId + ", Status: " + paymentStatus + 
               ", PaymentToken: " + (paymentToken != null ? paymentToken : "N/A") + ")";
    }
}

// --- Main System Class ---

/**
 * The main class that orchestrates the entire parking system.
 */
class ParkingLot {
    private static final double CAR_RATE_PER_HOUR = 10.0;
    private static final double BIKE_RATE_PER_HOUR = 5.0;

    private final List<ParkingSpot> carSpots;
    private final List<ParkingSpot> bikeSpots;
    private final Map<String, ParkingTicket> activeTickets;

    public ParkingLot(int carSpotsCount, int bikeSpotsCount) {
        this.carSpots = new ArrayList<>();
        for (int i = 1; i <= carSpotsCount; i++) {
            this.carSpots.add(new ParkingSpot("C-" + i, VehicleType.CAR));
        }

        this.bikeSpots = new ArrayList<>();
        for (int i = 1; i <= bikeSpotsCount; i++) {
            this.bikeSpots.add(new ParkingSpot("B-" + i, VehicleType.BIKE));
        }

        this.activeTickets = new HashMap<>();
    }

    public Optional<ParkingSpot> findAvailableSpot(VehicleType vehicleType) {
        List<ParkingSpot> spots = (vehicleType == VehicleType.CAR) ? this.carSpots : this.bikeSpots;
        return spots.stream().filter(spot -> !spot.isOccupied()).findFirst();
    }

    public Optional<ParkingTicket> assignSpot(Vehicle vehicle) {
        if (activeTickets.containsKey(vehicle.getVehicleNumber())) {
            System.out.println("Error: Vehicle " + vehicle.getVehicleNumber() + " is already parked.");
            return Optional.empty();
        }

        Optional<ParkingSpot> availableSpot = findAvailableSpot(vehicle.getVehicleType());
        if (availableSpot.isEmpty()) {
            System.out.println("Sorry, no available spots for " + vehicle.getVehicleType() + ".");
            return Optional.empty();
        }

        ParkingSpot spot = availableSpot.get();
        spot.occupySpot();
        ParkingTicket ticket = new ParkingTicket(vehicle, spot);
        activeTickets.put(vehicle.getVehicleNumber(), ticket);

        System.out.println("Welcome! Assigned " + spot.getSpotType() + " spot " + spot.getSpotId() +
                           " to vehicle " + vehicle.getVehicleNumber() + ".");
        return Optional.of(ticket);
    }
    
    public double calculateFee(ParkingTicket ticket) {
        long hours = ticket.calculateHoursParked();
        VehicleType vehicleType = ticket.getSpotId().startsWith("C-") ? VehicleType.CAR : VehicleType.BIKE;
        double rate = (vehicleType == VehicleType.CAR) ? CAR_RATE_PER_HOUR : BIKE_RATE_PER_HOUR;
        return hours * rate;
    }

    public void processExit(String vehicleNumber, String paymentToken) {
        if (!activeTickets.containsKey(vehicleNumber)) {
            System.out.println("Error: Vehicle " + vehicleNumber + " not found in the parking lot.");
            return;
        }

        ParkingTicket ticket = activeTickets.get(vehicleNumber);
        ticket.updateExitDetails(paymentToken);
        
        // Calculate and display fee
        long hoursParked = ticket.calculateHoursParked();
        double fee = calculateFee(ticket);
        System.out.println("Vehicle " + vehicleNumber + " parked for " + hoursParked + " hour(s).");
        System.out.println("Total fee: $" + String.format("%.2f", fee));


        String spotId = ticket.getSpotId();
        List<ParkingSpot> spots = spotId.startsWith("C-") ? this.carSpots : this.bikeSpots;
        
        Optional<ParkingSpot> spotToFree = spots.stream().filter(s -> s.getSpotId().equals(spotId)).findFirst();

        spotToFree.ifPresent(spot -> {
            spot.freeSpot();
            System.out.println("Vehicle " + vehicleNumber + " has exited from spot " + spot.getSpotId() + ". Spot is now available.");
        });

        activeTickets.remove(vehicleNumber);
        System.out.println("Finalized Ticket: " + ticket);
    }
    
    public void printLotStatus() {
        System.out.println("Car Spots: " + this.carSpots);
        System.out.println("Bike Spots: " + this.bikeSpots);
        System.out.println("Active Tickets: " + this.activeTickets);
    }
}


// --- Driver Class to Run the System ---
public class ParkingLotSystem {
    public static void main(String[] args) throws InterruptedException {
        // 1. Initialize a parking lot with 2 car spots and 2 bike spots
        ParkingLot parkingLot = new ParkingLot(2, 2);
        System.out.println("--- Parking Lot Initialized ---");
        parkingLot.printLotStatus();
        System.out.println();

        // 2. Create some vehicles
        Vehicle car1 = new Vehicle("KA-01-HH-1234", VehicleType.CAR);
        Vehicle car2 = new Vehicle("MH-12-AB-5678", VehicleType.CAR);
        Vehicle bike1 = new Vehicle("TN-22-C-9999", VehicleType.BIKE);
        Vehicle car3NoSpot = new Vehicle("DL-03-X-4321", VehicleType.CAR);

        // 3. Park the vehicles
        System.out.println("--- Parking Vehicles ---");
        parkingLot.assignSpot(car1);
        parkingLot.assignSpot(bike1);
        parkingLot.assignSpot(car2);
        System.out.println("\n--- Current Lot Status ---");
        parkingLot.printLotStatus();
        System.out.println();

        // 4. Try to park a car when no spots are available
        System.out.println("--- Attempting to Park with No Spots ---");
        parkingLot.assignSpot(car3NoSpot);
        System.out.println();
        
        // 5. Simulate time passing before a vehicle exits
        System.out.println("...simulating 2 seconds of parking time...");
        Thread.sleep(2000); // Wait for 2 seconds

        // 6. A vehicle exits the lot
        System.out.println("\n--- Processing Vehicle Exit ---");
        // Assume payment was processed and we received a token
        String paymentApprovalToken = "tok_1a2b3c4d5e6f7g8h9i";
        parkingLot.processExit(car1.getVehicleNumber(), paymentApprovalToken);
        System.out.println("\n--- Current Lot Status After Exit ---");
        parkingLot.printLotStatus();
        System.out.println();

        // 7. The third car now finds a spot
        System.out.println("--- Parking the Third Car ---");
        parkingLot.assignSpot(car3NoSpot);
        System.out.println("\n--- Final Lot Status ---");
        parkingLot.printLotStatus();
    }
}
