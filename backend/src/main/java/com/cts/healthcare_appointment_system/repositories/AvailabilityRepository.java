package com.cts.healthcare_appointment_system.repositories;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.cts.healthcare_appointment_system.models.Availability;
public interface AvailabilityRepository extends JpaRepository<Availability, Integer>, JpaSpecificationExecutor<Availability> {
    public Optional<Availability> findByDoctorUserIdAndTimeSlotStartAndTimeSlotEnd(int doctorId, LocalDateTime timeSlotSlart, LocalDateTime timeSlotEnd);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Availability a WHERE a.availabilityId = :id")
    public Optional<Availability> findByIdForUpdate(@Param("id") Integer id);

    @Query("SELECT a FROM Availability a WHERE a.doctor.userId = :doctorId AND a.timeSlotEnd > :now")
    public List<Availability> findFutureByDoctor(@Param("doctorId") int doctorId, @Param("now") LocalDateTime now);

    @Query("SELECT COUNT(a) FROM Availability a WHERE a.isAvailable = :available")
    public long countByAvailabilityStatus(@Param("available") boolean available);

    @Query("""
            SELECT COUNT(a) > 0 FROM Availability a
            WHERE a.doctor.userId = :doctorId
              AND (:excludedAvailabilityId IS NULL OR a.availabilityId <> :excludedAvailabilityId)
              AND a.timeSlotStart < :timeSlotEnd
              AND a.timeSlotEnd > :timeSlotStart
            """)
    public boolean existsDoctorAvailabilityOverlap(
            @Param("doctorId") int doctorId,
            @Param("timeSlotStart") LocalDateTime timeSlotStart,
            @Param("timeSlotEnd") LocalDateTime timeSlotEnd,
            @Param("excludedAvailabilityId") Integer excludedAvailabilityId);

    // Close every open slot whose end time has passed, including slots from earlier days
    @Query(value = "SELECT * FROM availabilities WHERE is_available = TRUE AND time_slot_end <= CURRENT_TIMESTAMP", nativeQuery = true)
    public List<Availability> findPastSlotsOfToday();
}
