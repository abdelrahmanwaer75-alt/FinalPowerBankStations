package datastructure.utils;

import java.util.Scanner;

public class InputHelper {
    private final Scanner scanner;

    // Creates a new InputHelper.
    public InputHelper(Scanner scanner) { this.scanner = scanner; }

    // Reads the int.
    public int readInt(String message) {
        System.out.print(message);
        while (!scanner.hasNextInt()) {
            scanner.nextLine();
            System.out.print("Enter a valid whole number: ");
        }
        int value = scanner.nextInt();
        scanner.nextLine();
        return value;
    }

    // Reads the long.
    public long readLong(String message) {
        System.out.print(message);
        while (!scanner.hasNextLong()) {
            scanner.nextLine();
            System.out.print("Enter a valid whole number: ");
        }
        long value = scanner.nextLong();
        scanner.nextLine();
        return value;
    }

    // Reads the double.
    public double readDouble(String message) {
        System.out.print(message);
        while (!scanner.hasNextDouble()) {
            scanner.nextLine();
            System.out.print("Enter a valid number: ");
        }
        double value = scanner.nextDouble();
        scanner.nextLine();
        return value;
    }

    // Reads the line.
    public String readLine(String message) {
        System.out.print(message);
        return scanner.nextLine();
    }
}
