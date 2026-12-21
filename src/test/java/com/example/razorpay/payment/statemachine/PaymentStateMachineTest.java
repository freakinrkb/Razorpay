package com.example.razorpay.payment.statemachine;

import com.example.razorpay.common.enums.PaymentEvent;
import com.example.razorpay.common.enums.PaymentStatus;
import com.example.razorpay.common.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PaymentStateMachineTest {

    private final PaymentStateMachine machine = new PaymentStateMachine();

    @Test
    void happyPathAuthorizingToCaptured() {
        assertEquals(PaymentStatus.AUTHORIZING, machine.transition(PaymentStatus.CREATED, PaymentEvent.AUTHORIZE_ATTEMPT));
        assertEquals(PaymentStatus.AUTHORIZED, machine.transition(PaymentStatus.AUTHORIZING, PaymentEvent.AUTHORIZE_SUCCESS));
        assertEquals(PaymentStatus.CAPTURING, machine.transition(PaymentStatus.AUTHORIZED, PaymentEvent.CAPTURE_REQUEST));
        assertEquals(PaymentStatus.CAPTURED, machine.transition(PaymentStatus.CAPTURING, PaymentEvent.CAPTURE_SUCCESS));
    }

    @Test
    void captureFromAuthorizingIsRejected() {
        assertThrows(InvalidStateTransitionException.class,
                () -> machine.transition(PaymentStatus.AUTHORIZING, PaymentEvent.CAPTURE_REQUEST));
    }

    @Test
    void refundTransitions() {
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, machine.transition(PaymentStatus.CAPTURED, PaymentEvent.REFUND_INIT));
        assertEquals(PaymentStatus.REFUNDED, machine.transition(PaymentStatus.PARTIALLY_REFUNDED, PaymentEvent.REFUND_COMPLETE));
        assertEquals(PaymentStatus.REFUNDED, machine.transition(PaymentStatus.CAPTURED, PaymentEvent.REFUND_COMPLETE));
    }

    @Test
    void settleTransition() {
        assertEquals(PaymentStatus.SETTLED, machine.transition(PaymentStatus.CAPTURED, PaymentEvent.SETTLE));
    }
}
