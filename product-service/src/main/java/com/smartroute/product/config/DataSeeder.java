package com.smartroute.product.config;

import com.smartroute.product.entity.Category;
import com.smartroute.product.entity.Product;
import com.smartroute.product.repository.CategoryRepository;
import com.smartroute.product.repository.ProductRepository;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inserts demo categories and products on the first start (only when both tables are empty).
 * A CommandLineRunner is executed once, right after the application context has started.
 * Disabled in tests with app.seed.enabled=false.
 */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public DataSeeder(CategoryRepository categoryRepository, ProductRepository productRepository) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (categoryRepository.count() > 0 || productRepository.count() > 0) {
            log.info("Seed data skipped: tables are not empty");
            return;
        }
        Category electronics = categoryRepository.save(new Category("Electronics",
                "Phones, audio and everyday gadgets"));
        Category home = categoryRepository.save(new Category("Home & Kitchen",
                "Appliances and utensils for the home"));
        Category books = categoryRepository.save(new Category("Books",
                "Programming and technology books"));
        Category fashion = categoryRepository.save(new Category("Fashion",
                "Clothing, footwear and bags"));
        Category sports = categoryRepository.save(new Category("Sports & Fitness",
                "Equipment for training and outdoor activity"));

        add(electronics, "Wireless Bluetooth Earbuds", "ELEC-1001", "1999.00", 120,
                "True wireless earbuds with noise isolation and 24 hour battery life with the case.");
        add(electronics, "20000 mAh Power Bank", "ELEC-1002", "1499.00", 80,
                "Fast charging power bank with two USB ports and one USB-C port.");
        add(electronics, "Smart Fitness Band", "ELEC-1003", "2499.00", 60,
                "Heart rate and sleep tracking, 10 day battery, water resistant.");
        add(home, "Stainless Steel Pressure Cooker 5L", "HOME-2001", "2199.00", 45,
                "Induction friendly pressure cooker with a safety valve and a long lasting gasket.");
        add(home, "Non-Stick Cookware Set (3 pieces)", "HOME-2002", "1799.00", 50,
                "Kadhai, frying pan and tawa with a durable non-stick coating.");
        add(home, "Electric Kettle 1.5L", "HOME-2003", "899.00", 100,
                "Auto shut-off electric kettle with a stainless steel body.");
        add(books, "Effective Java (3rd Edition)", "BOOK-3001", "749.00", 70,
                "Best practices for the Java platform by Joshua Bloch.");
        add(books, "Spring in Action (6th Edition)", "BOOK-3002", "899.00", 55,
                "A practical guide to building applications with Spring and Spring Boot.");
        add(fashion, "Men's Cotton Casual Shirt", "FASH-4001", "999.00", 90,
                "Regular fit full sleeve cotton shirt, machine washable.");
        add(fashion, "Canvas Backpack 25L", "FASH-4002", "1299.00", 65,
                "Water resistant backpack with a padded laptop compartment.");
        add(sports, "Yoga Mat 6mm", "SPRT-5001", "599.00", 150,
                "Anti-slip, easy to clean exercise mat with a carry strap.");
        add(sports, "Adjustable Dumbbell Set 20kg", "SPRT-5002", "3499.00", 30,
                "Adjustable plates with a secure locking collar for home workouts.");

        log.info("Seeded {} categories and {} products", categoryRepository.count(), productRepository.count());
    }

    private void add(Category category, String name, String sku, String price, int stock, String description) {
        Product product = new Product();
        product.setName(name);
        product.setSku(sku);
        product.setPrice(new BigDecimal(price));
        product.setStockQuantity(stock);
        product.setDescription(description);
        product.setActive(true);
        product.setCategory(category);
        product.setImageUrl("https://picsum.photos/seed/" + sku.toLowerCase() + "/400/300");
        productRepository.save(product);
    }
}
