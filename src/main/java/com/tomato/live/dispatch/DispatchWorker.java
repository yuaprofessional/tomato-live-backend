package com.tomato.live.dispatch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class DispatchWorker {
    private static final Logger log=LoggerFactory.getLogger(DispatchWorker.class);
    private final DispatchService dispatch;
    public DispatchWorker(DispatchService dispatch){this.dispatch=dispatch;}
    @Scheduled(fixedDelay=300) public void work(){try{dispatch.processOne();}catch(Exception e){log.error("Dispatch job failed",e);}}
    @Scheduled(fixedDelay=1000) public void expire(){try{dispatch.expireOffers();}catch(Exception e){log.error("Offer expiry failed",e);}}
}
