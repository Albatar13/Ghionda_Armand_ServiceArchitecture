package fr.insa.ms.inventory_service.model;

public class StockCheck {
    private int productId;
    private int requested;
    private int available;
    private boolean sufficient;

    public StockCheck() {}

    public StockCheck(int productId, int requested, int available, boolean sufficient) {
        this.productId = productId;
        this.requested = requested;
        this.available = available;
        this.sufficient = sufficient;
    }

    public int getProductId() { return productId; }
    public void setProductId(int productId) { this.productId = productId; }

    public int getRequested() { return requested; }
    public void setRequested(int requested) { this.requested = requested; }

    public int getAvailable() { return available; }
    public void setAvailable(int available) { this.available = available; }

    public boolean isSufficient() { return sufficient; }
    public void setSufficient(boolean sufficient) { this.sufficient = sufficient; }
}