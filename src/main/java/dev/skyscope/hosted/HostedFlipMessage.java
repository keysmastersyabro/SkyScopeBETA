package dev.skyscope.hosted;

import dev.skyscope.flips.FlipOpportunity;

/** Compact wire metadata kept separate from the pricing model. */
public record HostedFlipMessage(FlipOpportunity opportunity, TraceMetadata trace, long sequence,
                                long serverSendAt, boolean serverAccepted) {
    public String traceId(){return trace.traceId();}
    /** The same flip with its times expressed in this computer's clock. */
    HostedFlipMessage withLocalClock(long offsetMillis){
        if(offsetMillis==0)return this;
        FlipOpportunity f=opportunity;
        return new HostedFlipMessage(new FlipOpportunity(f.auctionId(),f.itemName(),f.itemTag(),f.purchasePrice(),f.estimatedWorth(),
            f.targetPrice(),f.netProfit(),f.roiPercent(),f.finder(),f.message(),f.receivedAt().plusMillis(offsetMillis),f.confidencePercent(),
            f.riskPercent(),f.estimatedFees(),f.soldSamples(),f.salesPerDay(),f.volatilityPercent(),f.category(),f.rarity(),f.valuationSource(),
            f.activeComparables(),f.estimatedSellHours(),f.auctionState(),f.purchasableAt()>0?f.purchasableAt()+offsetMillis:0),
            trace,sequence,serverSendAt,serverAccepted);
    }
    public record TraceMetadata(String traceId,long sourceGeneration,long auctionCreatedAt,
            long sourceRequestStartedAt,long sourceResponseAt,long auctionParsedAt,
            long collectorFirstSeenAt,long itemNbtDecodeStartedAt,long itemNbtDecodeCompleteAt,
            long normalizationStartedAt,long normalizationCompleteAt,long candidateLookupStartedAt,
            long candidateLookupCompleteAt,long valuationStartedAt,long valuationCompleteAt,
            long marketChecksCompleteAt,long filtersCompleteAt,long flipDetectionCompleteAt,
            long deduplicationStartedAt,long deduplicationCompleteAt,long backendPublishedAt,
            long regionalMessageEmittedAt,long centralBackendReceivedAt,long deliveryQueuedAt,
            long activityVerificationStartedAt,long activityVerificationCompleteAt,
            long userRoutingStartedAt,long userRoutingCompleteAt,long serializationCompleteAt,
            long websocketWriteInitiatedAt,long websocketWriteCompletedAt) {}
}
