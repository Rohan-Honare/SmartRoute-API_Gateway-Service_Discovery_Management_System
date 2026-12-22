package com.smartroute.payment.entity;

/** Payment channels accepted by the simulation. No card data is ever collected. */
public enum PaymentMethod {
    CARD,
    UPI,
    NET_BANKING,
    WALLET
}
