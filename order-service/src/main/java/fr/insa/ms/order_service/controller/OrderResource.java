package fr.insa.ms.order_service.controller;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import fr.insa.ms.order_service.model.Customer;
import fr.insa.ms.order_service.model.Order;
import fr.insa.ms.order_service.model.Reservation;


@RestController
@RequestMapping("/orders")
public class OrderResource {

	// recup variables git
    @Value("${db.name}") private String dbName;
    @Value("${db.uri}")  private String dbUri;

    // Injection du client HTTP car on fait appel à d'autres MS
    @Autowired
    private RestTemplate restTemplate;

    
    private static final String CUSTOMER  = "http://customer-service/customers/";
    private static final String INVENTORY = "http://inventory-service/inventory/";

    // stockage des commandes
    private final Map<Integer, Order> db = new ConcurrentHashMap<>();
    private final AtomicInteger seq = new AtomicInteger(0);

    private void logDb() {
        System.out.println("Connexion à la BDD : " + dbName + " à l'URI : " + dbUri);
    }

    //création d'une commande en vérifiant id client et objets
    @PostMapping
    public ResponseEntity<Order> create(@RequestBody Order o) {
        logDb();
        try {
            
            restTemplate.getForObject(CUSTOMER + o.getCustomerId(), Customer.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Client inconnu");
        }
        
        o.setId(seq.incrementAndGet());
        
        //methode détaillée en dessous
        o.setStatus(reserveStock(o));
        db.put(o.getId(), o);
        return ResponseEntity.status(HttpStatus.CREATED).body(o);
    }
    
    // Statuts de la commande : Retourne CONFIRMED si le stock était dispo, sinon PENDING_STOCK
    private String reserveStock(Order o) {
        try {
            Reservation r = restTemplate.postForObject(
                    INVENTORY + "reservations",
                    new Reservation(o.getId(), o.getProductId(), o.getQuantity(), null),
                    Reservation.class);
            return (r != null && "RESERVED".equals(r.getStatus())) ? "CONFIRMED" : "PENDING_STOCK";
        } catch (HttpClientErrorException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Produit inconnu");
        }
    }

    // Lire toutes les commande
    @GetMapping
 // Lire toutes les commandes (avec mise à jour automatique des statuts)
    public Collection<Order> all() { 
        logDb(); 
        for (Order o : db.values()) {
            if ("PENDING_STOCK".equals(o.getStatus())) {
                try {
                    Reservation r = restTemplate.getForObject(INVENTORY + "reservations/" + o.getId(), Reservation.class);
                    if (r != null && "RESERVED".equals(r.getStatus())) {
                        o.setStatus("CONFIRMED");
                    }
                } catch (Exception e) {
                    // Si l'inventaire ne répond pas pour cette commande, on conserve son statut actuel
                }
            }
        }
        return db.values(); 
    }
    
    // Lire une commande via son id
    @GetMapping("/{id}")
    public ResponseEntity<Order> get(@PathVariable int id) {
        logDb();
        Order o = db.get(id);
        if (o == null) return ResponseEntity.notFound().build();
        
     // Si la commande attend du stock, on vérifie si inventory-service l'a validée entre-temps
        if ("PENDING_STOCK".equals(o.getStatus())) {
            Reservation r = restTemplate.getForObject(INVENTORY + "reservations/" + id, Reservation.class);
            if (r != null && "RESERVED".equals(r.getStatus())) {
                o.setStatus("CONFIRMED");
            }
        }
        return ResponseEntity.ok(o);
    }

    //MAJ d'une commande
    @PutMapping("/{id}")
    public ResponseEntity<Order> update(@PathVariable int id, @RequestBody Order o) {
        if (!db.containsKey(id)) return ResponseEntity.notFound().build();
        restTemplate.delete(INVENTORY + "reservations/" + id);
        o.setId(id);
        o.setStatus(reserveStock(o));
        db.put(id, o);
        return ResponseEntity.ok(o);
    }

    //Supprimer commande
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable int id) {
        if (db.remove(id) == null) return ResponseEntity.notFound().build();
        restTemplate.delete(INVENTORY + "reservations/" + id);
        return ResponseEntity.noContent().build();
    }

}