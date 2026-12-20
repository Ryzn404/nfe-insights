package com.nfeinsights.dashboard;

import java.time.LocalDate;
import java.util.List;

public record FilterOptions(List<Supplier> suppliers, List<String> ufs, LocalDate minDate, LocalDate maxDate) {

    public record Supplier(String document, String name) {}
}
