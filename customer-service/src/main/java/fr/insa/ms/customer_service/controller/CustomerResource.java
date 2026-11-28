package fr.insa.ms.customer_service.controller;


import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import fr.insa.ms.customer_service.model.Customer;

@RestController
@RequestMapping("/customers")
public class CustomerResource {

	//recup valeur sur github
    @Value("${db.name}") private String dbName;
    @Value("${db.uri}")  private String dbUri;

    private final Map<Integer, Customer> db = new ConcurrentHashMap<>();
    private final AtomicInteger seq = new AtomicInteger(0);

    private void logDb() {
        System.out.println("Connexion à la BDD : " + dbName + " à l'URI : " + dbUri);
    }

    // Creation client
    @PostMapping
    public ResponseEntity<Customer> create(@RequestBody Customer c) {
        logDb();
        c.setId(seq.incrementAndGet());
        db.put(c.getId(), c);
        return ResponseEntity.status(HttpStatus.CREATED).body(c);
    }
    
    // Lecture tous les clients
    @GetMapping
    public Collection<Customer> all() { 
        logDb(); 
        return db.values(); 
    }

    //Lecture d'un client avec son id
    @GetMapping("/{id}")
    public ResponseEntity<Customer> get(@PathVariable int id) {
        logDb();
        Customer c = db.get(id);
        return c == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(c);
    }

    //MAj d'un client avec son id
    @PutMapping("/{id}")
    public ResponseEntity<Customer> update(@PathVariable int id, @RequestBody Customer c) {
        if (!db.containsKey(id)) return ResponseEntity.notFound().build();
        c.setId(id);
        db.put(id, c);
        return ResponseEntity.ok(c);
    }

    //Supprimer un client
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable int id) {
        return db.remove(id) == null
                ? ResponseEntity.notFound().build() : ResponseEntity.noContent().build();
    }
}