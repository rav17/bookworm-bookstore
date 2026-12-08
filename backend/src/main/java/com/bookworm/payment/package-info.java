@ApplicationModule(
        displayName = "Payment",
        allowedDependencies = {"order::payment-confirmation", "order::refund-work", "contract", "platform"})
package com.bookworm.payment;

import org.springframework.modulith.ApplicationModule;
