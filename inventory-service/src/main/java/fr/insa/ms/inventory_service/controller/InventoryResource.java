package fr.insa.ms.inventory_service.controller;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import fr.insa.ms.inventory_service.model.Item;
import fr.insa.ms.inventory_service.model.Reservation;
import fr.insa.ms.inventory_service.model.StockCheck;

@RestController
@RequestMapping("/inventory")
public class InventoryResource {
	
	// recup les valeurs du config-server Github 
    @Value("${db.name}") private String dbName;
    @Value("${db.uri}")  private String dbUri;

    // creation des structures pour la "BDD"
    private final Map<Integer, Item> items = new ConcurrentHashMap<>();
    private final Map<Integer, Reservation> reservations = new ConcurrentHashMap<>();
    private final AtomicInteger seq = new AtomicInteger(0);

    private void logDb() {
        System.out.println("Connection à la BDD : " + dbName + " à l'URI : " + dbUri);
    }

    //creation d'un produit
    @PostMapping("/items")
    public Item addItem(@RequestBody Item item) {
        logDb();
        item.setProductId(seq.incrementAndGet());
        items.put(item.getProductId(), item);
        return item;
    }

    // lecture de tous les produits
    @GetMapping("/items")
    public Collection<Item> allItems() { 
        logDb(); 
        return items.values(); 
    }

    // lecture d'un produit avec son id
    @GetMapping("/items/{productId}")
    public ResponseEntity<Item> getItem(@PathVariable int productId) {
        logDb();
        Item i = items.get(productId);
        return i == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(i);
    }

    // MAJ d'un produit
    @PutMapping("/items/{productId}")
    public ResponseEntity<Item> updateItem(@PathVariable int productId, @RequestBody Item item) {
        if (!items.containsKey(productId)) return ResponseEntity.notFound().build();
        item.setProductId(productId);
        items.put(productId, item);
        return ResponseEntity.ok(item);
    }

    // suppression d'un produit
    @DeleteMapping("/items/{productId}")
    public ResponseEntity<Void> deleteItem(@PathVariable int productId) {
        return items.remove(productId) == null
                ? ResponseEntity.notFound().build() : ResponseEntity.noContent().build();
    }

    //verifie si la qté delandée d'un produit (id) est en stock
    @GetMapping("/items/{productId}/availability")
    public ResponseEntity<StockCheck> availability(@PathVariable int productId,
                                                   @RequestParam int quantity) {
        logDb();
        Item i = items.get(productId);
        if (i == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(new StockCheck(productId, quantity, i.getQuantity(),
                                                i.getQuantity() >= quantity));
    }
    
    // ajouter du stock d'un produit (et vérifier si ça débloque des commandes)
    @PostMapping("/items/{productId}/restock")
    public synchronized ResponseEntity<Item> restock(@PathVariable int productId,
                                                     @RequestParam int quantity) {
        Item item = items.get(productId);
        if (item == null) return ResponseEntity.notFound().build();
        item.setQuantity(item.getQuantity() + quantity);
        
        reservations.values().stream()
            .filter(r -> r.getProductId() == productId && "BACKORDERED".equals(r.getStatus()))
            .sorted(Comparator.comparingInt(Reservation::getOrderId))
            .forEach(r -> {
                if (item.getQuantity() >= r.getQuantity()) {
                    item.setQuantity(item.getQuantity() - r.getQuantity());
                    r.setStatus("RESERVED");
                }
            });
        return ResponseEntity.ok(item);
    }

    // faire demande de reservation stock pour une commande
    @PostMapping("/reservations")
    public synchronized ResponseEntity<Reservation> reserve(@RequestBody Reservation r) {
        logDb();
        Item item = items.get(r.getProductId());
        if (item == null) return ResponseEntity.notFound().build();
        if (item.getQuantity() >= r.getQuantity()) {
            item.setQuantity(item.getQuantity() - r.getQuantity());
            r.setStatus("RESERVED");
        } else {
            r.setStatus("BACKORDERED");
        }
        reservations.put(r.getOrderId(), r);
        return ResponseEntity.ok(r);
    }

    // voir etat reservation avec son ID
    @GetMapping("/reservations/{orderId}")
    public ResponseEntity<Reservation> getReservation(@PathVariable int orderId) {
        Reservation r = reservations.get(orderId);
        return r == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(r);
    }

    //Supprimer reservation (libere le stock)
    @DeleteMapping("/reservations/{orderId}")
    public synchronized ResponseEntity<Void> release(@PathVariable int orderId) {
        Reservation r = reservations.remove(orderId);
        if (r == null) return ResponseEntity.notFound().build();
        if ("RESERVED".equals(r.getStatus())) {
            Item item = items.get(r.getProductId());
            if (item != null) item.setQuantity(item.getQuantity() + r.getQuantity());
        }
        return ResponseEntity.noContent().build();
    }

    //Lister reservations bloquées par manque de stock
    @GetMapping("/backorders")
    public List<Reservation> backorders() {
        return reservations.values().stream()
                .filter(r -> "BACKORDERED".equals(r.getStatus())).toList();
    }
}