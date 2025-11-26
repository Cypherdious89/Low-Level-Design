package Elevator;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// =================================================================================
// 1. ENUMS - Defining the core states and directions for the system.
// =================================================================================

/**
 * Defines the direction of the elevator's movement.
 */
enum Direction {
    UP,
    DOWN,
    IDLE
}

/**
 * Defines the operational state of the elevator.
 */
enum ElevatorState {
    MOVING,
    IDLE
}

/**
 * Defines the state of the elevator doors.
 */
enum DoorState {
    OPEN,
    CLOSED
}

// =================================================================================
// 2. REQUESTS - Interface and classes for user requests.
// =================================================================================

/**
 * A common interface for any type of request in the system.
 */
interface Request {
    int getFloor();
}

/**
 * Represents a request made from inside an elevator.
 */
class InternalRequest implements Request {
    private final int destinationFloor;

    public InternalRequest(int destinationFloor) {
        this.destinationFloor = destinationFloor;
    }

    @Override
    public int getFloor() {
        return destinationFloor;
    }

    @Override
    public String toString() {
        return "Internal request to floor " + destinationFloor;
    }
}

/**
 * Represents a request made from a floor button.
 */
class ExternalRequest implements Request {
    private final int sourceFloor;
    private final Direction direction;

    public ExternalRequest(int sourceFloor, Direction direction) {
        this.sourceFloor = sourceFloor;
        this.direction = direction;
    }

    @Override
    public int getFloor() {
        return sourceFloor;
    }

    public Direction getDirection() {
        return direction;
    }

    @Override
    public String toString() {
        return "External " + direction + " request from floor " + sourceFloor;
    }
}

// =================================================================================
// 3. CORE COMPONENTS - Elevator, Door, and supporting classes.
// =================================================================================

/**
 * Represents the elevator doors.
 */
class Door {
    private volatile DoorState state;

    public Door() {
        this.state = DoorState.CLOSED;
    }

    public void open() {
        System.out.println("Door is opening.");
        this.state = DoorState.OPEN;
        try {
            Thread.sleep(1000); // Simulate time to open
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void close() {
        System.out.println("Door is closing.");
        this.state = DoorState.CLOSED;
        try {
            Thread.sleep(1000); // Simulate time to close
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public DoorState getState() {
        return state;
    }
}

/**
 * Represents an Elevator car. It runs on its own thread.
 */
class Elevator implements Runnable {
    private final int id;
    private volatile int currentFloor;
    private volatile Direction direction;
    private volatile ElevatorState state;
    private final Door door;

    // Using TreeSet for automatic sorting and no duplicates.
    // upStops are floors to visit while going up (natural order).
    private final NavigableSet<Integer> upStops = new TreeSet<>();
    // downStops are floors to visit while going down (reverse order).
    private final NavigableSet<Integer> downStops = new TreeSet<>(Comparator.reverseOrder());

    public Elevator(int id, int startFloor) {
        this.id = id;
        this.currentFloor = startFloor;
        this.direction = Direction.IDLE;
        this.state = ElevatorState.IDLE;
        this.door = new Door();
        System.out.printf("Elevator %d initialized at floor %d%n", id, startFloor);
    }

    public int getId() {
        return id;
    }

    public int getCurrentFloor() {
        return currentFloor;
    }

    public Direction getDirection() {
        return direction;
    }

    public ElevatorState getElevatorState() {
        return state;
    }

    public int getUpStopsCount() {
        synchronized (upStops) {
            return upStops.size();
        }
    }

    public int getDownStopsCount() {
        synchronized (downStops) {
            return downStops.size();
        }
    }

    /**
     * Adds a new stop request. This can be called from other threads.
     * 
     * @param floor The floor to stop at.
     */
    public void addStop(int floor) {
        if (floor == currentFloor)
            return;

        System.out.printf("Elevator %d: Received request for floor %d%n", id, floor);

        // Decide which queue to add the stop to based on current state
        if (this.direction == Direction.UP) {
            if (floor > currentFloor) {
                synchronized (upStops) {
                    upStops.add(floor);
                }
            } else {
                synchronized (downStops) {
                    downStops.add(floor);
                }
            }
        } else if (this.direction == Direction.DOWN) {
            if (floor < currentFloor) {
                synchronized (downStops) {
                    downStops.add(floor);
                }
            } else {
                synchronized (upStops) {
                    upStops.add(floor);
                }
            }
        } else { // IDLE
            if (floor > currentFloor) {
                synchronized (upStops) {
                    upStops.add(floor);
                }
                this.direction = Direction.UP;
            } else {
                synchronized (downStops) {
                    downStops.add(floor);
                }
                this.direction = Direction.DOWN;
            }
            this.state = ElevatorState.MOVING;
        }
    }

    @Override
    public void run() {
        while (true) {
            if (state == ElevatorState.IDLE) {
                // Wait until a request is added
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                continue;
            }

            processRequests();

            try {
                Thread.sleep(2000); // Simulate travel time between floors
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    /**
     * The core logic for processing the elevator's movement and stops.
     */
    private void processRequests() {
        if (direction == Direction.UP) {
            move(upStops, downStops, Direction.DOWN);
        } else if (direction == Direction.DOWN) {
            move(downStops, upStops, Direction.UP);
        }
    }

    private void move(NavigableSet<Integer> primaryStops, NavigableSet<Integer> secondaryStops,
            Direction nextDirection) {
        Integer nextStop;
        synchronized (primaryStops) {
            nextStop = primaryStops.pollFirst(); // Get and remove the next stop
        }

        if (nextStop != null) {
            // Move to the next stop
            while (currentFloor != nextStop) {
                if (direction == Direction.UP)
                    currentFloor++;
                else
                    currentFloor--;
                System.out.printf("Elevator %d: Moving %s to floor %d%n", id, direction, currentFloor);
                try {
                    Thread.sleep(1500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            // Arrived at the stop
            System.out.printf("Elevator %d: Arrived at floor %d. Opening doors.%n", id, currentFloor);
            door.open();
            // Simulate passenger exchange
            door.close();
        } else {
            // Primary queue is empty, switch direction if there are requests in the other
            // direction
            synchronized (secondaryStops) {
                if (!secondaryStops.isEmpty()) {
                    System.out.printf("Elevator %d: Finished %s requests. Switching to %s.%n", id, direction,
                            nextDirection);
                    direction = nextDirection;
                } else {
                    System.out.printf("Elevator %d: All requests completed. Going IDLE at floor %d.%n", id,
                            currentFloor);
                    state = ElevatorState.IDLE;
                    direction = Direction.IDLE;
                }
            }
        }
    }
}

// =================================================================================
// 4. CONTROLLER - The brain of the system.
// =================================================================================

/**
 * Singleton class to manage the entire elevator system.
 */
class ElevatorSystem {
    private static ElevatorSystem instance;
    private final List<Elevator> elevators;
    private final Queue<ExternalRequest> requestQueue;
    private final ExecutorService elevatorExecutor;
    private final int numFloors;

    private ElevatorSystem(int numElevators, int numFloors) {
        this.numFloors = numFloors;
        this.elevators = new ArrayList<>();
        this.requestQueue = new ConcurrentLinkedQueue<>();
        this.elevatorExecutor = Executors.newFixedThreadPool(numElevators);

        for (int i = 1; i <= numElevators; i++) {
            Elevator elevator = new Elevator(i, 1); // Start all at floor 1
            elevators.add(elevator);
            elevatorExecutor.submit(elevator);
        }

        // A separate thread to dispatch requests from the queue
        Thread dispatcherThread = new Thread(this::dispatchRequests);
        dispatcherThread.setDaemon(true);
        dispatcherThread.start();
    }

    public static synchronized ElevatorSystem getInstance(int numElevators, int numFloors) {
        if (instance == null) {
            instance = new ElevatorSystem(numElevators, numFloors);
        }
        return instance;
    }

    /**
     * Adds an external request to the central queue.
     * 
     * @param request The external request from a floor.
     */
    public void addRequest(ExternalRequest request) {
        System.out.println("System: Received request: " + request);
        requestQueue.add(request);
    }

    /**
     * Simulates a user pressing a button inside an elevator.
     */
    public void addInternalRequest(int elevatorId, int floor) {
        elevators.stream()
                .filter(e -> e.getId() == elevatorId)
                .findFirst()
                .ifPresent(e -> e.addStop(floor));
    }

    /**
     * The core logic for assigning an external request to the best elevator.
     */
    private void dispatchRequests() {
        while (true) {
            if (!requestQueue.isEmpty()) {
                ExternalRequest request = requestQueue.poll();
                if (request != null) {
                    System.out.println("System: Dispatching request: " + request);
                    Elevator bestElevator = findBestElevator(request);
                    bestElevator.addStop(request.getFloor());
                }
            }
            try {
                Thread.sleep(100); // Check for new requests periodically
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    /**
     * Finds the most suitable elevator for a given request.
     * Strategy:
     * 1. An elevator moving towards the request floor in the same direction.
     * 2. An idle elevator.
     * 3. An elevator with the fewest pending stops.
     */
    private Elevator findBestElevator(ExternalRequest request) {
        Elevator bestChoice = null;
        int minDistance = Integer.MAX_VALUE;

        // Priority 1: Elevator moving towards the request in the same direction
        for (Elevator elevator : elevators) {
            if (elevator.getDirection() == request.getDirection()) {
                if (request.getDirection() == Direction.UP && elevator.getCurrentFloor() <= request.getFloor()) {
                    int distance = request.getFloor() - elevator.getCurrentFloor();
                    if (distance < minDistance) {
                        minDistance = distance;
                        bestChoice = elevator;
                    }
                } else if (request.getDirection() == Direction.DOWN
                        && elevator.getCurrentFloor() >= request.getFloor()) {
                    int distance = elevator.getCurrentFloor() - request.getFloor();
                    if (distance < minDistance) {
                        minDistance = distance;
                        bestChoice = elevator;
                    }
                }
            }
        }

        if (bestChoice != null) {
            System.out.printf("System: Found best elevator %d (on path) for request %s%n", bestChoice.getId(), request);
            return bestChoice;
        }

        // Priority 2: Idle elevator
        minDistance = Integer.MAX_VALUE;
        for (Elevator elevator : elevators) {
            if (elevator.getElevatorState() == ElevatorState.IDLE) {
                int distance = Math.abs(elevator.getCurrentFloor() - request.getFloor());
                if (distance < minDistance) {
                    minDistance = distance;
                    bestChoice = elevator;
                }
            }
        }

        if (bestChoice != null) {
            System.out.printf("System: Found best elevator %d (idle) for request %s%n", bestChoice.getId(), request);
            return bestChoice;
        }

        // Priority 3: Elevator with fewest stops (fallback)
        int minStops = Integer.MAX_VALUE;
        for (Elevator elevator : elevators) {
            int totalStops = elevator.getUpStopsCount() + elevator.getDownStopsCount();
            if (totalStops < minStops) {
                minStops = totalStops;
                bestChoice = elevator;
            }
        }

        System.out.printf("System: Found best elevator %d (fallback) for request %s%n", bestChoice.getId(), request);
        return bestChoice;
    }

    public void shutdown() {
        elevatorExecutor.shutdownNow();
    }
}

// =================================================================================
// 5. MAIN CLASS - Driver to run the simulation.
// =================================================================================

public class Main {
    public static void main(String[] args) throws InterruptedException {
        int numElevators = 2;
        int numFloors = 10;

        System.out.println("Starting Elevator System...");
        ElevatorSystem system = ElevatorSystem.getInstance(numElevators, numFloors);

        // --- Simulate a sequence of events ---

        System.out.println("\n--- SIMULATION 1: Basic requests ---");
        // Request an elevator to go UP from floor 2
        system.addRequest(new ExternalRequest(2, Direction.UP));
        Thread.sleep(1000); // Wait for dispatch

        // User gets in elevator 1 and presses button for floor 7
        system.addInternalRequest(1, 7);
        Thread.sleep(500);

        // Another person on floor 8 wants to go DOWN
        system.addRequest(new ExternalRequest(8, Direction.DOWN));
        Thread.sleep(1000);

        // User gets in elevator 2 and presses button for floor 1
        system.addInternalRequest(2, 1);
        Thread.sleep(3000);

        System.out.println("\n--- SIMULATION 2: Multiple overlapping requests ---");
        system.addRequest(new ExternalRequest(3, Direction.UP));
        system.addRequest(new ExternalRequest(4, Direction.UP)); // Elevator 1 should pick this up on its way to 7

        Thread.sleep(20000); // Let the simulation run for a while

        System.out.println("\n--- Simulation finished ---");
        system.shutdown();
    }
}
