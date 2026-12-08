@ApplicationModule(
        displayName = "Order",
        allowedDependencies = {
            "cart::order-checkout", "catalog::order-stock", "member::order-address",
            "shipping::fulfillment", "contract", "platform"
        })
package com.bookworm.order;

import org.springframework.modulith.ApplicationModule;
