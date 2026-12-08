package com.example.ticketgeneratereply;


import java.util.List;

import com.example.ticketgeneratereply.db.Ticket;

public class AnalyzedTicket {

    public Ticket.TicketPriority getPriority() {
        return this.priority;
    }

    public void setPriority(Ticket.TicketPriority priority) {
        this.priority = priority;
    }

    public TicketCategory getCategory() {
        return this.category;
    }

    public void setCategory(TicketCategory category) {
        this.category = category;
    }

    public String getSentimentSummary() {
        return this.sentimentSummary;
    }

    public void setSentimentSummary(String sentimentSummary) {
        this.sentimentSummary = sentimentSummary;
    }

    public List<String> getExtractedKeywords() {
        return this.extractedKeywords;
    }

    public void setExtractedKeywords(List<String> extractedKeywords) {
        this.extractedKeywords = extractedKeywords;
    }
    private Ticket.TicketPriority priority;
    private TicketCategory category;
    private String sentimentSummary;
    private List<String> extractedKeywords;
    // Getters and setters
}


