package com.shopcentral.order.cart;

import com.shopcentral.order.flags.FeatureFlagService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Adding a line to the cart, cut down to the one rule this example is about: a line holds at most
 * {@code maxQuantityPerLine} units, read from the feature flags on every request.
 */
@RestController
public class CartController {

    public record AddLine(String sku, int quantity) {
    }

    private final FeatureFlagService flags;

    public CartController(FeatureFlagService flags) {
        this.flags = flags;
    }

    @PostMapping("/api/cart/line-items")
    public ResponseEntity<?> addLine(@RequestBody AddLine line) {
        int max = flags.maxQuantityPerLine();
        if (line.quantity() > max) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Max " + max + " units per line (" + line.sku() + " has " + line.quantity() + ").");
            problem.setType(URI.create("https://shopcentral.test/problems/quantity-limit"));
            problem.setTitle("Quantity limit");
            problem.setProperty("code", "quantity-limit");
            return ResponseEntity.unprocessableContent().body(problem);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(line);
    }
}
