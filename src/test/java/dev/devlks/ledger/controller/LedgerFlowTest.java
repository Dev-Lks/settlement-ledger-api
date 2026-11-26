package dev.devlks.ledger.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.devlks.ledger.repository.AppUserRepository;
import dev.devlks.ledger.repository.LedgerAccountRepository;
import dev.devlks.ledger.repository.LedgerEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LedgerFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LedgerEntryRepository entryRepository;

    @Autowired
    private LedgerAccountRepository accountRepository;

    @Autowired
    private AppUserRepository userRepository;

    @BeforeEach
    void cleanDb() {
        entryRepository.deleteAll();
        accountRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void shouldEnforceRbacIdempotencyAtomicTransferAndCsvExport() throws Exception {
        String adminToken = registerAndGetToken("admin1", "secret123", "ADMIN");
        String operatorToken = registerAndGetToken("op1", "secret123", "OPERATOR");

        // Operator cannot create ledger accounts (RBAC 403)
        mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code": "HOUSE-BRL", "ownerName": "Treasury", "currency": "BRL"}
                                """))
                .andExpect(status().isForbidden());

        // Admin creates two accounts
        mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code": "HOUSE-BRL", "ownerName": "Treasury", "currency": "BRL"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value(0));

        mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code": "AGENT-01", "ownerName": "Agent Alpha", "currency": "BRL"}
                                """))
                .andExpect(status().isCreated());

        // Credit HOUSE-BRL twice with the same Idempotency-Key -> balance must only reflect once
        String creditPayload = """
                {"entryType": "CREDIT", "amount": 1000.00, "reference": "Settlement funding"}
                """;
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/accounts/HOUSE-BRL/entries")
                            .header("Authorization", "Bearer " + operatorToken)
                            .header("Idempotency-Key", "fund-key-1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(creditPayload))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.balanceAfter").value(1000.00));
        }

        // Atomic transfer from HOUSE-BRL to AGENT-01
        mockMvc.perform(post("/api/transfers")
                        .header("Authorization", "Bearer " + operatorToken)
                        .header("Idempotency-Key", "xfer-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceCode": "HOUSE-BRL", "targetCode": "AGENT-01", "amount": 250.50, "reference": "Agent payout"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.debitEntry.balanceAfter").value(749.50))
                .andExpect(jsonPath("$.creditEntry.balanceAfter").value(250.50));

        mockMvc.perform(get("/api/accounts/HOUSE-BRL")
                        .header("Authorization", "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(749.50));

        mockMvc.perform(get("/api/accounts/AGENT-01/statement.csv")
                        .header("Authorization", "Bearer " + operatorToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("AGENT-01,CREDIT,250.50,250.50")));
    }

    private String registerAndGetToken(String username, String password, String role) throws Exception {
        String body = """
                {"username": "%s", "password": "%s", "role": "%s"}
                """.formatted(username, password, role);
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }
}
