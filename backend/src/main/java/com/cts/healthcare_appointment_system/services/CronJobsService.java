package com.cts.healthcare_appointment_system.services;

import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.cts.healthcare_appointment_system.models.Availability;
import com.cts.healthcare_appointment_system.repositories.AvailabilityRepository;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@AllArgsConstructor
public class CronJobsService {

    private AvailabilityRepository availabilityRepo;

    // Find all the past time slots of the current date, and make them unavailable, automatically
    @Scheduled(cron = "0 * * ? * *")   
    public void markPastAvailabilitiesUnavailable(){
        // Find all the past slots of today
        List<Availability> availabilities = availabilityRepo.findPastSlotsOfToday();

        // Close past slots. A visit is completed only when the doctor marks it.
        availabilities.forEach(av -> {
            if (av.isAvailable()) {
                av.setAvailable(false);
                availabilityRepo.save(av);
                log.info("Closed past availability with id: {}", av.getAvailabilityId());
            }
        });

    }
}
