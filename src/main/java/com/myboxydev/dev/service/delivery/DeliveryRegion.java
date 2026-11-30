package com.myboxydev.dev.service.delivery;

import java.text.Normalizer;
import java.util.Collection;

/**
 * Região do vendedor: a cidade da loja ({@code stores.location}, "Cidade - UF") mais as cidades
 * que ele escolhe. Comparação sem acento, caixa ou espaços extras.
 */
public final class DeliveryRegion {
  private DeliveryRegion() {}

  public record City(String city, String state) {}

  /** "Santos - SP" → City("Santos", "SP"); nulo se não estiver no formato. */
  public static City parse(String location) {
    if (location == null) return null;
    int dash = location.lastIndexOf('-');
    if (dash <= 0 || dash == location.length() - 1) return null;
    String city = location.substring(0, dash).trim();
    String state = location.substring(dash + 1).trim();
    return city.isEmpty() || state.length() != 2 ? null : new City(city, state);
  }

  public static boolean isLocal(String storeLocation, Collection<City> extraCities, String buyerCity, String buyerState) {
    String buyer = key(buyerCity, buyerState);
    City storeCity = parse(storeLocation);
    if (storeCity != null && key(storeCity.city(), storeCity.state()).equals(buyer)) return true;
    return extraCities.stream().anyMatch(c -> key(c.city(), c.state()).equals(buyer));
  }

  static String key(String city, String state) {
    return normalize(city) + "|" + normalize(state);
  }

  private static String normalize(String value) {
    if (value == null) return "";
    return Normalizer.normalize(value, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").replaceAll("\\s+", " ").trim().toLowerCase();
  }
}
