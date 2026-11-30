package com.myboxydev.dev.service.order;

import com.myboxydev.dev.dto.OrderDTO;
import com.myboxydev.dev.model.OrderModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.UserAddressRepository;
import com.myboxydev.dev.service.seller.SellerStoreService;
import org.springframework.stereotype.Component;

/**
 * Endereço de retirada: o endereço de origem do vendedor (o mesmo do frete). Só aparece para o
 * comprador em pedidos de retirada já pagos.
 */
@Component
public class PickupAddressResolver {
  private final SellerProfileRepository sellerProfileRepository;
  private final UserAddressRepository userAddressRepository;

  public PickupAddressResolver(SellerProfileRepository sellerProfileRepository, UserAddressRepository userAddressRepository) {
    this.sellerProfileRepository = sellerProfileRepository;
    this.userAddressRepository = userAddressRepository;
  }

  public OrderDTO.OrderAddress forOrder(OrderModel order, StoreModel store) {
    if (!"PICKUP_LOCAL".equals(order.getDeliveryType()) || store == null || store.getSellerProfileId() == null) return null;
    return sellerProfileRepository.findById(store.getSellerProfileId())
            .map(seller -> seller.getUserProfile().getId())
            .flatMap(userId -> SellerStoreService.originAddress(
                    userAddressRepository.findByUserProfileIdOrderByIsPrimaryDescCreatedAtDesc(userId)))
            .map(a -> new OrderDTO.OrderAddress(store.getName(), a.getStreet(), a.getNumber(), a.getComplement(),
                    a.getNeighborhood(), a.getCity(), a.getState(), a.getPostalCode()))
            .orElse(null);
  }
}
