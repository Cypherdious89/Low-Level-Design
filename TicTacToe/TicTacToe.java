package TicTacToe;

import java.util.Scanner;
import java.util.Random;
import java.util.InputMismatchException;

/**
 * Main class to start the Tic-Tac-Toe game.
 */
public class TicTacToe {
    public static void main(String[] args) {
        // Create a new game instance with a Human player and an AI player.
        Game game = new Game();
        // Start the game loop.
        game.start();
    }
}

// ====================================================================
// 1. ENUMS - For representing fixed states
// ====================================================================

/**
 * Represents the marks that can be placed on the board.
 * Provides a type-safe way to manage player symbols.
 */
enum Symbol {
    X('X'),
    O('O'),
    EMPTY(' ');

    private final char displayChar;

    Symbol(char displayChar) {
        this.displayChar = displayChar;
    }

    @Override
    public String toString() {
        return String.valueOf(displayChar);
    }
}

/**
 * Represents the possible states of the game.
 * Used to control the main game loop.
 */
enum GameState {
    IN_PROGRESS,
    WIN,
    DRAW
}


// ====================================================================
// 2. BOARD CLASS - Manages the game grid
// ====================================================================

/**
 * Manages the state and logic of the Tic-Tac-Toe grid.
 * It is responsible for placing marks and checking for end conditions.
 */
class Board {
    private final Symbol[][] grid;
    private final int size;

    /**
     * Constructor to initialize the board.
     * @param size The dimension of the square board (e.g., 3 for a 3x3 board).
     */
    public Board(int size) {
        this.size = size;
        this.grid = new Symbol[size][size];
        // Initialize all cells to EMPTY.
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                grid[i][j] = Symbol.EMPTY;
            }
        }
    }

    /**
     * Places a player's symbol on the board at the specified location.
     * @param row The row to place the mark.
     * @param col The column to place the mark.
     * @param symbol The player's symbol (X or O).
     * @return true if the mark was placed successfully, false otherwise (e.g., cell occupied).
     */
    public boolean placeMark(int row, int col, Symbol symbol) {
        if (row < 0 || row >= size || col < 0 || col >= size || grid[row][col] != Symbol.EMPTY) {
            return false; // Invalid move
        }
        grid[row][col] = symbol;
        return true;
    }

    /**
     * Checks if the specified player has won the game.
     * @param symbol The symbol of the player to check for a win.
     * @return true if the player has won, false otherwise.
     */
    public boolean checkWin(Symbol symbol) {
        // Check rows and columns
        for (int i = 0; i < size; i++) {
            boolean rowWin = true;
            boolean colWin = true;
            for (int j = 0; j < size; j++) {
                if (grid[i][j] != symbol) rowWin = false;
                if (grid[j][i] != symbol) colWin = false;
            }
            if (rowWin || colWin) return true;
        }

        // Check diagonals
        boolean diag1Win = true;
        boolean diag2Win = true;
        for (int i = 0; i < size; i++) {
            if (grid[i][i] != symbol) diag1Win = false;
            if (grid[i][size - 1 - i] != symbol) diag2Win = false;
        }
        return diag1Win || diag2Win;
    }

    /**
     * Checks if the board is completely full.
     * @return true if no empty cells are left, false otherwise.
     */
    public boolean isFull() {
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                if (grid[i][j] == Symbol.EMPTY) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Displays the current state of the board to the console.
     */
    public void display() {
        System.out.println("\n-------------");
        for (int i = 0; i < size; i++) {
            System.out.print("| ");
            for (int j = 0; j < size; j++) {
                System.out.print(grid[i][j] + " | ");
            }
            System.out.println("\n-------------");
        }
        System.out.println();
    }
}


// ====================================================================
// 3. PLAYER HIERARCHY - Defines player behaviors
// ====================================================================

/**
 * Abstract class representing a player.
 * Defines the contract that all player types (Human, AI) must adhere to.
 */
abstract class Player {
    protected String name;
    protected Symbol symbol;

    public Player(String name, Symbol symbol) {
        this.name = name;
        this.symbol = symbol;
    }

    public String getName() {
        return name;
    }

    public Symbol getSymbol() {
        return symbol;
    }

    /**
     * Abstract method for making a move. Each subclass must implement its own logic.
     * @param board The game board on which to make a move.
     */
    public abstract void makeMove(Board board);
}

/**
 * Represents a human player who provides input via the console.
 */
class HumanPlayer extends Player {
    private final Scanner scanner;

    public HumanPlayer(String name, Symbol symbol) {
        super(name, symbol);
        this.scanner = new Scanner(System.in);
    }

    @Override
    public void makeMove(Board board) {
        while (true) {
            try {
                System.out.print(name + " (" + symbol + "), enter your move (row and column): ");
                int row = scanner.nextInt();
                int col = scanner.nextInt();

                if (board.placeMark(row, col, this.symbol)) {
                    break; // Exit loop on valid move
                } else {
                    System.out.println("Invalid move. The cell is already taken or out of bounds. Try again.");
                }
            } catch (InputMismatchException e) {
                System.out.println("Invalid input. Please enter numbers for row and column.");
                scanner.next(); // Clear the invalid input
            }
        }
    }
}

/**
 * Represents a simple AI player that makes a random valid move.
 */
class AIPlayer extends Player {
    private final Random random;

    public AIPlayer(String name, Symbol symbol) {
        super(name, symbol);
        this.random = new Random();
    }

    @Override
    public void makeMove(Board board) {
        System.out.println(name + " (" + symbol + ") is thinking...");
        try {
            // Add a small delay to simulate thinking.
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        int size = 3; // Assuming a 3x3 board for this simple AI
        while (true) {
            int row = random.nextInt(size);
            int col = random.nextInt(size);

            if (board.placeMark(row, col, this.symbol)) {
                System.out.println(name + " placed their mark at (" + row + ", " + col + ").");
                break; // Exit loop on valid move
            }
            // If the move is invalid, the loop will continue to find another random spot.
        }
    }
}


// ====================================================================
// 4. GAME CLASS - The main game orchestrator
// ====================================================================

/**
 * The main engine for the Tic-Tac-Toe game.
 * It orchestrates the game flow, manages players, and checks the game state.
 */
class Game {
    private final Board board;
    private final Player[] players;
    private Player currentPlayer;
    private GameState state;

    /**
     * Constructor to set up the game.
     */
    public Game() {
        this.board = new Board(3); // Standard 3x3 board
        this.players = new Player[2];
        this.players[0] = new HumanPlayer("Player 1", Symbol.X);
        this.players[1] = new AIPlayer("Computer", Symbol.O);
        this.currentPlayer = players[0]; // Player 1 starts
        this.state = GameState.IN_PROGRESS;
    }

    /**
     * Starts and manages the main game loop.
     */
    public void start() {
        System.out.println("--- Tic-Tac-Toe Game Started ---");
        while (state == GameState.IN_PROGRESS) {
            playTurn();
        }
        endGame();
    }

    /**
     * Executes a single turn for the current player.
     */
    private void playTurn() {
        board.display();
        currentPlayer.makeMove(board);
        checkEndConditions();
        if (state == GameState.IN_PROGRESS) {
            switchPlayer();
        }
    }

    /**
     * Switches the current player to the other player.
     */
    private void switchPlayer() {
        currentPlayer = (currentPlayer == players[0]) ? players[1] : players[0];
    }

    /**
     * Checks if the game has ended in a win or a draw.
     */
    private void checkEndConditions() {
        if (board.checkWin(currentPlayer.getSymbol())) {
            state = GameState.WIN;
        } else if (board.isFull()) {
            state = GameState.DRAW;
        }
    }

    /**
     * Displays the final result of the game.
     */
    private void endGame() {
        board.display();
        System.out.println("--- Game Over ---");
        if (state == GameState.WIN) {
            System.out.println("Congratulations! " + currentPlayer.getName() + " (" + currentPlayer.getSymbol() + ") has won!");
        } else if (state == GameState.DRAW) {
            System.out.println("It's a draw! Well played by both.");
        }
    }
}
