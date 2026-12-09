package com.example.ticketgeneratereply.datainit;

import com.example.ticketgeneratereply.db.KnowledgeEmbedding;
import com.example.ticketgeneratereply.db.KnowledgeEmbeddingRepository;
import com.example.ticketgeneratereply.db.Customer;
import com.example.ticketgeneratereply.db.CustomerRepository;
import com.example.ticketgeneratereply.db.Message;
import com.example.ticketgeneratereply.db.MessageRepository;
import com.example.ticketgeneratereply.db.Ticket;
import com.example.ticketgeneratereply.db.TicketRepository;
import com.example.ticketgeneratereply.TenantContext;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    private final KnowledgeEmbeddingRepository embeddingRepository;
    private final EmbeddingModel embeddingModel;
    private final CustomerRepository customerRepository;
    private final MessageRepository messageRepository;
    private final TicketRepository ticketRepository;

    public DataInitializer(KnowledgeEmbeddingRepository embeddingRepository,
                           EmbeddingModel embeddingModel,
                           CustomerRepository customerRepository,
                           MessageRepository messageRepository,
                           TicketRepository ticketRepository) {
        this.embeddingRepository = embeddingRepository;
        this.embeddingModel = embeddingModel;
        this.customerRepository = customerRepository;
        this.messageRepository = messageRepository;
        this.ticketRepository = ticketRepository;
    }

    @Override
    public void run(String... args) throws Exception {
        String testTenant = "uk-retail-test-ltd";

        // Force the multi-tenant context holder manually for this initialization thread
        TenantContext.setCurrentTenantId(testTenant);

        System.out.println("Checking data presence for tenant: " + testTenant);

        try {
            seedDashboardTickets(testTenant);

            try {
                long count = embeddingRepository.countByTenantId(testTenant);

                if (count == 0) {
                    System.out.println("Seeding knowledge base vectors for " + testTenant + " using local Bge model...");

                    seedChunk(testTenant, "Password Reset Policy",
                            "To reset your password, navigate to the portal login screen and click on Forgot Password. Enter your registered email address.");

                    seedChunk(testTenant, "Billing Discrepancies",
                            "If a profile reports a double charge on their credit card statement, duplicate system transactions are flagged automatically and refunded within 3 days.");

                    System.out.println("Local Java data initialization completely finished!");
                } else {
                    System.out.println("Tenant knowledge table already has " + count + " active data records.");
                }
            } catch (Exception e) {
                System.err.println("Knowledge data initialization skipped: " + e.getMessage());
            }
        } finally {
            TenantContext.clear(); // Always clean up context allocations
        }
    }

    private void seedDashboardTickets(String tenantId) {
        if (!ticketRepository.findByTenantId(tenantId).isEmpty()) {
            seedDemoDraftIfMissing(tenantId);
            System.out.println("Dashboard tickets already exist for tenant: " + tenantId);
            return;
        }

        seedTicket(tenantId, "Duplicate charge on monthly subscription",
                "Ava Thompson", "ava.thompson@example.com",
                Ticket.TicketStatus.OPEN, Ticket.TicketPriority.HIGH,
                "BILLING", 0.94,
                "I was charged twice for this month's subscription. Could you check the duplicate payment?",
                null);
        seedTicket(tenantId, "Unable to reset account password",
                "Noah Williams", "noah.williams@example.com",
                Ticket.TicketStatus.NEW, Ticket.TicketPriority.MEDIUM,
                "ACCOUNT_ACCESS", 0.81,
                "The password reset email never arrives, even after I request it again.",
                null);
        seedTicket(tenantId, "Users cannot access the service",
                "Mia Patel", "mia.patel@example.com",
                Ticket.TicketStatus.AI_PROPOSED, Ticket.TicketPriority.URGENT,
                "OUTAGE", 0.97,
                "Our team is unable to sign in to the service. This is affecting all users.",
                "Thanks for letting us know. We're sorry your team is unable to sign in. We're reviewing the access issue and will update you as soon as we have more information. If the issue is urgent, please share when it started and any error message you see.");

        System.out.println("Seeded dashboard tickets for tenant: " + tenantId);
    }

    private void seedDemoDraftIfMissing(String tenantId) {
        messageRepository.findFirstByTicket_TenantIdAndTicket_SubjectAndAiProposedDraftIsNullOrderByCreatedAtDesc(
                        tenantId, "Users cannot access the service")
                .ifPresent(message -> {
                    message.setAiProposedDraft("Thanks for letting us know. We're sorry your team is unable to sign in. We're reviewing the access issue and will update you as soon as we have more information. If the issue is urgent, please share when it started and any error message you see.");
                    messageRepository.save(message);
                });
    }

    private void seedTicket(String tenantId, String subject, String customerName, String customerEmail,
                            Ticket.TicketStatus status, Ticket.TicketPriority priority,
                            String classification, double confidence, String messageBody, String aiDraft) {
        Customer customer = new Customer();
        customer.setTenantId(tenantId);
        customer.setName(customerName);
        customer.setEmail(customerEmail);
        customer = customerRepository.save(customer);

        Ticket ticket = new Ticket();
        ticket.setTenantId(tenantId);
        ticket.setSubject(subject);
        ticket.setCustomer(customer);
        ticket.setStatus(status);
        ticket.setPriority(priority);
        ticket.setAiClassification(classification);
        ticket.setAiConfidenceScore(confidence);

        Message message = new Message();
        message.setBody(messageBody);
        message.setSenderEmail(customerEmail);
        message.setSenderType(Message.SenderType.CUSTOMER);
        message.setAiProposedDraft(aiDraft);
        ticket.addMessage(message);

        ticketRepository.save(ticket);
    }

    private void seedChunk(String tenantId, String title, String text) {
        KnowledgeEmbedding doc = new KnowledgeEmbedding();

        // REMOVED doc.setId(...) COMPLETELY.
        // Your entity handles its own key assignment automatically!

        doc.setTenantId(tenantId);
        doc.setReferenceTitle(title);
        doc.setRawContentChunk(text);

        // Extract the raw float[] array directly from your local Bge model
        float[] vectors = embeddingModel.embed(text).content().vector();

        // Pass the float[] array directly to your setter
        doc.setEmbedding(vectors);

        embeddingRepository.save(doc);
    }

}
