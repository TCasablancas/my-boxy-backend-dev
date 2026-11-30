package com.myboxydev.dev.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "stores")
public class StoreModel {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String location;

    @Column(nullable = false)
    private String image;

    @Column(nullable = false)
    private BigDecimal rating;

    /** CEP de onde a loja despacha (8 dígitos). Nulo: usa o CEP padrão do Melhor Envio. */
    @Column(name = "origin_postal_code", length = 8)
    private String originPostalCode;

    /** Vendedor dono da loja ({@code seller_profiles.id}). Nulo: loja de demonstração. */
    @Column(name = "seller_profile_id", unique = true)
    private UUID sellerProfileId;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "store_categories",
            joinColumns = @JoinColumn(name = "store_id"),
            inverseJoinColumns = @JoinColumn(name = "category_id")
    )
    private Set<CategoryModel> categories = new HashSet<>();

    public StoreModel() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getImage() { return image; }
    public void setImage(String image) { this.image = image; }
    public BigDecimal getRating() { return rating; }
    public void setRating(BigDecimal rating) { this.rating = rating; }
    public String getOriginPostalCode() { return originPostalCode; }
    public void setOriginPostalCode(String originPostalCode) { this.originPostalCode = originPostalCode; }
    public UUID getSellerProfileId() { return sellerProfileId; }
    public void setSellerProfileId(UUID sellerProfileId) { this.sellerProfileId = sellerProfileId; }
    public Set<CategoryModel> getCategories() { return categories; }
    public void setCategories(Set<CategoryModel> categories) { this.categories = categories; }
}