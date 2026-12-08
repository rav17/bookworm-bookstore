@ApplicationModule(
        displayName = "Cart",
        allowedDependencies = {"catalog::cart-offers", "contract", "platform"})
package com.bookworm.cart;

import org.springframework.modulith.ApplicationModule;
