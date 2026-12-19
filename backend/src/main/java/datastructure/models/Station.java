package datastructure.models;

public class Station {
    private long id;
    private String name;
    private int totalPowerBanks;
    private int availablePowerBanks;
    private boolean active;
    private double pricePerMinute;

    // Creates a new Station.
    public Station(long id, String name, int total, int available) {
        this(id, name, total, available, true, 0.166667);
    }

    // Creates a new Station.
    public Station(long id, String name, int total, int available, boolean active, double pricePerMinute) {
        this.id = id;
        this.name = name;
        this.totalPowerBanks = total;
        this.availablePowerBanks = available;
        this.active = active;
        this.pricePerMinute = pricePerMinute;
    }

    // Returns the id.
    public long getId() { return id; }
    // Returns the name.
    public String getName() { return name; }
    // Returns the total power banks.
    public int getTotalPowerBanks() { return totalPowerBanks; }
    // Returns the available power banks.
    public int getAvailablePowerBanks() { return availablePowerBanks; }
    // Returns true if active.
    public boolean isActive() { return active; }
    // Returns the price per minute.
    public double getPricePerMinute() { return pricePerMinute; }

    // Sets the name.
    public void setName(String name) { this.name = name; }
    // Sets the available power banks.
    public void setAvailablePowerBanks(int n) { this.availablePowerBanks = n; }
    // Sets the total power banks.
    public void setTotalPowerBanks(int n) { this.totalPowerBanks = n; }
    // Sets the active.
    public void setActive(boolean active) { this.active = active; }
    // Sets the price per minute.
    public void setPricePerMinute(double price) { this.pricePerMinute = price; }

    @Override
    // Returns this object as text.
    public String toString() {
        return "Station{id=" + id + ", name=" + name + ", available="
                + availablePowerBanks + "/" + totalPowerBanks + ", active=" + active
                + ", price/minute=" + pricePerMinute + "}";
    }
}
