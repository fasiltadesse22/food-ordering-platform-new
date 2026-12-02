package com.academy.foodordering.domain;

import com.academy.foodordering.infrastructure.InMemoryOrderRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.academy.foodordering.domain.OrderIntakeInvariants.Violation.*;

/** Counterexamples for recordable intake; no SQL/merchant/payment assertions. */
class OrderIntakeInvariantsTest {
    private static final OrderId ID = new OrderId(UUID.fromString("0de53bc6-e3d9-4d5f-b9a4-2a6e98cd5125"));
    private static final CustomerId CUSTOMER = new CustomerId(UUID.fromString("05f95ebe-c7dd-4d54-9124-6e8e5e1dfc91"));
    private static final RestaurantId RESTAURANT = new RestaurantId("cedar-kitchen");
    private static final Instant NOW = Instant.parse("2026-12-02T00:00:00Z");
    private static Order.OrderLine line(String code, int qty, long price, long total) {
        return new Order.OrderLine(code, "Fixture item", qty, price, total);
    }
    private static Order order(List<Order.OrderLine> lines, long total) {
        return new Order(ID,CUSTOMER,RESTAURANT,lines,total,NOW);
    }
    private static void violates(Order candidate, OrderIntakeInvariants.Violation code) {
        var inspected = OrderIntakeInvariants.inspect(candidate);
        assertFalse(inspected.valid());
        assertTrue(inspected.violations().contains(code), ()->inspected.violations().toString());
        assertThrows(IllegalStateException.class, ()->OrderIntakeInvariants.requireRecordable(candidate));
    }

    @Test void correctMultiLineQuotePassesWholeSnapshotCheck() {
        var sample=order(List.of(line("lentil-bowl",2,1250,2500),
                                 line("injera-combo",1,1800,1800)),4300);
        assertTrue(OrderIntakeInvariants.inspect(sample).valid());
        assertEquals(List.of(),OrderIntakeInvariants.inspect(sample).violations());
        assertDoesNotThrow(()->OrderIntakeInvariants.requireRecordable(sample));
    }
    @Test void validIndividualLineValuesStillDoNotProveCorrectAggregateTotal() {
        violates(order(List.of(line("lentil-bowl",2,1250,2500)),2400),QUOTED_TOTAL_MISMATCH);
    }
    @Test void validBasketShapeButWrongLineAmountFails() {
        violates(order(List.of(line("lentil-bowl",2,1250,2400)),2500),LINE_TOTAL_MISMATCH);
    }
    @Test void duplicateItemCodesCannotMasqueradeAsDistinctIntakeLines() {
        violates(order(List.of(line("lentil-bowl",1,1250,1250),
                               line("lentil-bowl",1,1250,1250)),2500),DUPLICATE_ITEM_CODE);
    }
    @Test void missingAndOversizedBasketAreNotRecordable() {
        violates(order(List.of(),0),EMPTY_OR_OVERSIZED_BASKET);
        var lines=java.util.stream.IntStream.range(0,21)
            .mapToObj(i->line("item-"+i,1,1,1)).toList();
        violates(order(lines,21),EMPTY_OR_OVERSIZED_BASKET);
    }
    @Test void invalidQuantityOrNegativePriceCannotBecomeRecordedQuote() {
        violates(order(List.of(line("lentil-bowl",0,1250,0)),0),INVALID_QUANTITY);
        violates(order(List.of(line("lentil-bowl",21,1250,26250)),26250),INVALID_QUANTITY);
        violates(order(List.of(line("lentil-bowl",1,-1,-1)),-1),NEGATIVE_UNIT_PRICE);
    }
    @Test void missingItemIdentityRejectsLocalDomainSnapshot() {
        violates(order(List.of(line(" ",1,1250,1250)),1250),BLANK_ITEM_IDENTITY);
        violates(order(List.of(new Order.OrderLine("lentil-bowl","  ",1,1250,1250)),1250),BLANK_ITEM_IDENTITY);
    }
    @Test void checkedIntegerArithmeticRejectsMultiplicationAndSumOverflows() {
        violates(order(List.of(line("lentil-bowl",2,Long.MAX_VALUE,0)),0),ARITHMETIC_OVERFLOW);
        violates(order(List.of(line("a",1,Long.MAX_VALUE,Long.MAX_VALUE),
                               line("b",1,1,1)),Long.MAX_VALUE),ARITHMETIC_OVERFLOW);
    }
    @Test void evenOneJvmRepositoryCanBeBypassedDirectlySoApplicationCheckIsNotAStoreConstraint() {
        var invalid=order(List.of(),-10);
        var repo=new InMemoryOrderRepository();
        // Explicit negative evidence: this low-level port has NO database constraint.
        repo.save(invalid);
        assertSame(invalid,repo.findById(ID).orElseThrow());
        assertFalse(OrderIntakeInvariants.inspect(repo.findById(ID).orElseThrow()).valid());
    }
}
