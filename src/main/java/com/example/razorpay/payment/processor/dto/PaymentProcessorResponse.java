package com.example.razorpay.payment.processor.dto;

@com.fasterxml.jackson.annotation.JsonTypeInfo(use = com.fasterxml.jackson.annotation.JsonTypeInfo.Id.NAME, include = com.fasterxml.jackson.annotation.JsonTypeInfo.As.PROPERTY, property = "type")
@com.fasterxml.jackson.annotation.JsonSubTypes({
        @com.fasterxml.jackson.annotation.JsonSubTypes.Type(value = PaymentProcessorResponse.Pending.class, name = "Pending"),
        @com.fasterxml.jackson.annotation.JsonSubTypes.Type(value = PaymentProcessorResponse.Success.class, name = "Success"),
        @com.fasterxml.jackson.annotation.JsonSubTypes.Type(value = PaymentProcessorResponse.Failure.class, name = "Failure")
})
public sealed interface PaymentProcessorResponse permits
        PaymentProcessorResponse.Pending,
        PaymentProcessorResponse.Success,
        PaymentProcessorResponse.Failure {

    record Pending(String processorReference) implements PaymentProcessorResponse {}

    record Success(String processorReference, String bankReference) implements PaymentProcessorResponse{}

    record Failure(String errorCode, String errorDescription) implements PaymentProcessorResponse{}
}
