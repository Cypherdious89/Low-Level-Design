import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Google Calendar System - Low Level Design Implementation
 * * This file contains the complete backend logic structure including:
 * 1. Data Models (POJOs)
 * 2. Enums
 * 3. Service Layer (Business Logic)
 * 4. Mock Database Layer
 */
public class GoogleCalendarSystem {

    // ==========================================
    // ENUMS
    // ==========================================

    public enum RecurrenceFreq {
        DAILY, WEEKLY, MONTHLY, YEARLY, NONE
    }

    public enum RsvpStatus {
        PENDING, ACCEPTED, DECLINED, TENTATIVE
    }

    // ==========================================
    // MODELS
    // ==========================================

    public static class User {
        private String id;
        private String email;

        public User(String id, String email) {
            this.id = id;
            this.email = email;
        }

        public String getId() { return id; }
        public String getEmail() { return email; }
        @Override public String toString() { return email; }
    }

    /**
     * Represents the logic for how an event repeats.
     * Simplified version of RFC 5545.
     */
    public static class RecurrenceRule {
        private RecurrenceFreq frequency;
        private LocalDateTime endDate; // Optional: when the series stops
        private int interval; // e.g., Every 2 weeks

        public RecurrenceRule(RecurrenceFreq frequency, int interval, LocalDateTime endDate) {
            this.frequency = frequency;
            this.interval = interval;
            this.endDate = endDate;
        }

        public RecurrenceFreq getFrequency() { return frequency; }
        public LocalDateTime getEndDate() { return endDate; }
        public int getInterval() { return interval; }
    }

    /**
     * Represents a stored row in the database.
     * A recurring meeting has ONE Event entry, regardless of how many times it happens.
     */
    public static class Event {
        private String id;
        private String title;
        private String ownerId;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private RecurrenceRule recurrenceRule; // Null if single event
        private Map<String, RsvpStatus> attendees; // UserId -> Status

        public Event(String id, String title, String ownerId, LocalDateTime start, LocalDateTime end) {
            this.id = id;
            this.title = title;
            this.ownerId = ownerId;
            this.startTime = start;
            this.endTime = end;
            this.recurrenceRule = null;
            this.attendees = new HashMap<>();
            this.attendees.put(ownerId, RsvpStatus.ACCEPTED);
        }

        public void setRecurrenceRule(RecurrenceRule rule) {
            this.recurrenceRule = rule;
        }

        public boolean isRecurring() {
            return recurrenceRule != null && recurrenceRule.getFrequency() != RecurrenceFreq.NONE;
        }

        public Duration getDuration() {
            return Duration.between(startTime, endTime);
        }

        // Getters
        public String getId() { return id; }
        public LocalDateTime getStartTime() { return startTime; }
        public LocalDateTime getEndTime() { return endTime; }
        public String getTitle() { return title; }
        public Map<String, RsvpStatus> getAttendees() { return attendees; }
        public RecurrenceRule getRecurrenceRule() { return recurrenceRule; }
    }

    /**
     * Represents a concrete instance of an event on a specific day.
     * This is what the UI renders. It is computed, not always stored.
     */
    public static class EventInstance implements Comparable<EventInstance> {
        private String eventId; // Refers back to parent Event
        private String title;
        private LocalDateTime start;
        private LocalDateTime end;
        private boolean isRecurringInstance;

        public EventInstance(String eventId, String title, LocalDateTime start, LocalDateTime end, boolean isRecurringInstance) {
            this.eventId = eventId;
            this.title = title;
            this.start = start;
            this.end = end;
            this.isRecurringInstance = isRecurringInstance;
        }

        @Override
        public String toString() {
            return String.format("[%s] %s : %s - %s", 
                isRecurringInstance ? "Recurring" : "Single", 
                title, start, end);
        }

        @Override
        public int compareTo(EventInstance other) {
            return this.start.compareTo(other.start);
        }
        
        public LocalDateTime getStart() { return start; }
        public LocalDateTime getEnd() { return end; }
    }

    // ==========================================
    // REPOSITORY (Interface & Mock)
    // ==========================================

    interface EventRepository {
        void save(Event event);
        Event findById(String id);
        List<Event> findByUserId(String userId); 
    }

    static class InMemoryEventRepository implements EventRepository {
        private Map<String, Event> db = new HashMap<>();

        @Override
        public void save(Event event) {
            db.put(event.getId(), event);
            System.out.println("DB: Saved event " + event.getTitle() + " (" + event.getId() + ")");
        }

        @Override
        public Event findById(String id) {
            return db.get(id);
        }

        @Override
        public List<Event> findByUserId(String userId) {
            // In a real DB, this would be an indexed query
            return db.values().stream()
                    .filter(e -> e.getAttendees().containsKey(userId))
                    .collect(Collectors.toList());
        }
    }

    // ==========================================
    // SERVICE LAYER (The Core Logic)
    // ==========================================

    public static class CalendarService {
        private EventRepository eventRepo;

        public CalendarService(EventRepository eventRepo) {
            this.eventRepo = eventRepo;
        }

        /**
         * 1. EVENT CRUD - Create
         * Checks for conflicts before saving.
         */
        public Event createEvent(String title, String ownerId, LocalDateTime start, LocalDateTime end, RecurrenceRule rrule) throws Exception {
            if (start.isAfter(end)) throw new IllegalArgumentException("Start time must be before end time");

            // Check conflicts for the owner
            if (hasConflict(ownerId, start, end)) {
                throw new Exception("Conflict detected for user " + ownerId + " at " + start);
            }

            String id = UUID.randomUUID().toString();
            Event event = new Event(id, title, ownerId, start, end);
            if (rrule != null) {
                event.setRecurrenceRule(rrule);
            }

            eventRepo.save(event);
            return event;
        }

        /**
         * 2. ATTENDEES & RSVP
         */
        public void inviteUser(String eventId, String userId) {
            Event event = eventRepo.findById(eventId);
            if (event != null) {
                event.getAttendees().put(userId, RsvpStatus.PENDING);
                // Real system: Send Notification / Email here
                System.out.println("Notification: Invited " + userId + " to " + event.getTitle());
            }
        }

        public void rsvp(String eventId, String userId, RsvpStatus status) {
            Event event = eventRepo.findById(eventId);
            if (event != null && event.getAttendees().containsKey(userId)) {
                event.getAttendees().put(userId, status);
                System.out.println("RSVP: " + userId + " is now " + status);
            }
        }

        /**
         * 3. CALENDAR VIEWS (The complex read)
         * Returns a list of EventInstances ready for rendering.
         * Merges single events and expanded recurring events.
         */
        public List<EventInstance> getEventsForRange(String userId, LocalDateTime rangeStart, LocalDateTime rangeEnd) {
            List<Event> storedEvents = eventRepo.findByUserId(userId);
            List<EventInstance> viewInstances = new ArrayList<>();

            for (Event event : storedEvents) {
                if (!event.isRecurring()) {
                    // Simple case: Single event
                    if (isOverlapping(event.getStartTime(), event.getEndTime(), rangeStart, rangeEnd)) {
                        viewInstances.add(new EventInstance(
                            event.getId(), event.getTitle(), event.getStartTime(), event.getEndTime(), false
                        ));
                    }
                } else {
                    // Complex case: Expand recurring event
                    List<EventInstance> expanded = expandRecurringEvent(event, rangeStart, rangeEnd);
                    viewInstances.addAll(expanded);
                }
            }

            Collections.sort(viewInstances);
            return viewInstances;
        }

        /**
         * 4. CONFLICT DETECTION
         * Checks if a specific time range overlaps with any existing event for a user.
         */
        public boolean hasConflict(String userId, LocalDateTime start, LocalDateTime end) {
            // We fetch all events (even recurring ones) and check if any instance touches the proposed slot.
            // Optimization: In real DB, we would filter by date range query first.
            List<EventInstance> existingEvents = getEventsForRange(userId, start, end);

            for (EventInstance instance : existingEvents) {
                if (isOverlapping(instance.getStart(), instance.getEnd(), start, end)) {
                    return true;
                }
            }
            return false;
        }

        // --- Helpers ---

        /**
         * Logic to calculate recurrence occurrences between a range.
         */
        private List<EventInstance> expandRecurringEvent(Event event, LocalDateTime rangeStart, LocalDateTime rangeEnd) {
            List<EventInstance> instances = new ArrayList<>();
            RecurrenceRule rule = event.getRecurrenceRule();
            Duration duration = event.getDuration();

            LocalDateTime currentStart = event.getStartTime();

            // 1. Fast forward to the range start if the meeting started a year ago
            // (Simplified logic: In production, use strict math to jump to start date)
            while (currentStart.isBefore(rangeStart)) {
                currentStart = nextOccurrence(currentStart, rule);
            }

            // 2. Collect instances within range
            while (currentStart.isBefore(rangeEnd) || currentStart.isEqual(rangeEnd)) {
                // Check if series ended
                if (rule.getEndDate() != null && currentStart.isAfter(rule.getEndDate())) {
                    break;
                }

                LocalDateTime currentEnd = currentStart.plus(duration);
                
                instances.add(new EventInstance(
                    event.getId(), 
                    event.getTitle(), 
                    currentStart, 
                    currentEnd, 
                    true
                ));

                currentStart = nextOccurrence(currentStart, rule);
            }

            return instances;
        }

        private LocalDateTime nextOccurrence(LocalDateTime current, RecurrenceRule rule) {
            switch (rule.getFrequency()) {
                case DAILY: return current.plusDays(rule.getInterval());
                case WEEKLY: return current.plusWeeks(rule.getInterval());
                case MONTHLY: return current.plusMonths(rule.getInterval());
                case YEARLY: return current.plusYears(rule.getInterval());
                default: return current.plusDays(1); // Fallback
            }
        }

        private boolean isOverlapping(LocalDateTime startA, LocalDateTime endA, LocalDateTime startB, LocalDateTime endB) {
            return startA.isBefore(endB) && endA.isAfter(startB);
        }
    }

    // ==========================================
    // MAIN EXECUTION (Simulation)
    // ==========================================

    public static void main(String[] args) {
        // Setup
        EventRepository repo = new InMemoryEventRepository();
        CalendarService service = new CalendarService(repo);

        User user = new User("u1", "alice@google.com");
        
        System.out.println("--- Scenario 1: Create Single Event ---");
        try {
            service.createEvent("Team Lunch", user.getId(), 
                LocalDateTime.of(2023, 10, 27, 12, 0), 
                LocalDateTime.of(2023, 10, 27, 13, 0), 
                null); // Single
        } catch (Exception e) { e.printStackTrace(); }

        System.out.println("\n--- Scenario 2: Create Recurring Daily Standup ---");
        try {
            RecurrenceRule dailyRule = new RecurrenceRule(RecurrenceFreq.DAILY, 1, LocalDateTime.of(2023, 12, 31, 0, 0));
            service.createEvent("Daily Standup", user.getId(),
                LocalDateTime.of(2023, 10, 27, 9, 0),
                LocalDateTime.of(2023, 10, 27, 9, 15),
                dailyRule);
        } catch (Exception e) { e.printStackTrace(); }

        System.out.println("\n--- Scenario 3: Check Conflicts ---");
        // Try to book something during the Standup on the next day (Oct 28)
        boolean conflict = service.hasConflict(user.getId(), 
            LocalDateTime.of(2023, 10, 28, 9, 5), 
            LocalDateTime.of(2023, 10, 28, 9, 30));
        System.out.println("Conflict on Oct 28 at 9:05? " + conflict); // Should be true

        System.out.println("\n--- Scenario 4: Get Monthly View (Expansion) ---");
        // Fetch view for 3 days
        List<EventInstance> view = service.getEventsForRange(user.getId(), 
            LocalDateTime.of(2023, 10, 27, 0, 0), 
            LocalDateTime.of(2023, 10, 30, 0, 0));
        
        for (EventInstance i : view) {
            System.out.println(i);
        }
    }
}