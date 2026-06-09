package com.okj.tracker.service;

import com.okj.tracker.model.enums.TimelinessStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Component
public class TimelinessCalculator {

    public record Result(TimelinessStatus status, int deviationDays) {}

    public Result calculate(LocalDate planned, LocalDate actual) {
        if (planned == null) {
            return new Result(TimelinessStatus.PENDING, 0);
        }
        LocalDate compareDate = actual != null ? actual : LocalDate.now();
        long days = ChronoUnit.DAYS.between(planned, compareDate);
        if (actual == null && compareDate.isBefore(planned)) {
            return new Result(TimelinessStatus.PENDING, 0);
        }
        if (days > 0) {
            return new Result(TimelinessStatus.OVERDUE, (int) -days);
        }
        if (days < 0) {
            return new Result(TimelinessStatus.AHEAD, (int) -days);
        }
        return new Result(TimelinessStatus.ON_TIME, 0);
    }
}
