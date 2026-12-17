package com.garageos.modules.employee.service;

import com.garageos.core.util.DisplayTime;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.garage.repository.GarageRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Garage-local days for people and attendance. A work date is the date in the garage's own time zone (V76, falling
 * back to {@link DisplayTime#DEFAULT_ZONE}); stored timestamps keep this schema's convention of LocalDateTime in the
 * server's zone ({@link Clock#getZone()}).
 */
@Component
public class GarageDays {

    /** [start, end) in stored (server-zone) time. */
    public record Window(LocalDateTime start, LocalDateTime end) {

        public boolean contains(LocalDateTime t) {
            return t != null && !t.isBefore(start) && t.isBefore(end);
        }

        public Window union(Window other) {
            if (other == null) {
                return this;
            }
            return new Window(start.isBefore(other.start) ? start : other.start,
                    end.isAfter(other.end) ? end : other.end);
        }
    }

    private final GarageRepository garageRepository;

    private final Clock clock;

    @Autowired
    public GarageDays(GarageRepository garageRepository) {
        this(garageRepository, Clock.systemDefaultZone());
    }

    public GarageDays(GarageRepository garageRepository, Clock clock) {
        this.garageRepository = garageRepository;
        this.clock = clock;
    }

    public Map<Long, Garage> load(Collection<Long> garageIds) {
        Map<Long, Garage> garages = new HashMap<>();
        garageRepository.findAllById(garageIds).forEach(g -> garages.put(g.getId(), g));
        return garages;
    }

    public ZoneId zone(Garage garage) {
        return DisplayTime.resolveZone(garage == null ? null : garage.getTimeZone());
    }

    public LocalDate today(ZoneId zone) {
        return LocalDate.now(clock.withZone(zone));
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    /** Whole garage-local days [from, to] as a stored-time window. */
    public Window window(ZoneId zone, LocalDate from, LocalDate to) {
        return new Window(toStored(from.atStartOfDay(zone).toOffsetDateTime()),
                toStored(to.plusDays(1).atStartOfDay(zone).toOffsetDateTime()));
    }

    public LocalDateTime toStored(OffsetDateTime t) {
        return t == null ? null : t.atZoneSameInstant(clock.getZone()).toLocalDateTime();
    }

    /** The garage-local date of a stored timestamp. */
    public LocalDate localDate(LocalDateTime stored, ZoneId zone) {
        return stored.atZone(clock.getZone()).withZoneSameInstant(zone).toLocalDate();
    }
}
