package de.guc.entities;

import java.time.LocalDate;

public record EntryOrCancellation(String givenName, String name, LocalDate date) {}
