package in.coderarmy.gatekeeper.management;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ApiManagementIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullControlPlaneLifecycleEnforcesRbacVersioningAndAudit() throws Exception {
        // 1. Register platform admin (bootstrap enabled in test properties)
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "admin-test",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        String adminToken = extractToken(adminLogin);

        // 2. Create organization + tenant admin
        MvcResult orgRes = mockMvc.perform(post("/api/organizations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Acme Payments",
                                  "slug": "acme",
                                  "adminUsername": "acme-admin",
                                  "adminPassword": "Password123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("acme"))
                .andReturn();

        long orgId = objectMapper.readTree(orgRes.getResponse().getContentAsString()).get("id").asLong();

        // 3. Log in as tenant admin
        MvcResult tenantLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "acme-admin",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationId").value(orgId))
                .andReturn();

        String tenantToken = extractToken(tenantLogin);

        // 4. Tenant admin cannot create organizations (RBAC enforcement)
        mockMvc.perform(post("/api/organizations")
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Rogue Org",
                                  "slug": "rogue"
                                }
                                """))
                .andExpect(status().isForbidden());

        // 5. Tenant admin creates a route with allowed methods + header rules
        MvcResult createRouteRes = mockMvc.perform(post("/api/routes")
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "routeId": "payments-v1",
                                  "name": "Payments API",
                                  "pathPattern": "/payments/**",
                                  "targetBaseUrl": "http://localhost:9000",
                                  "targetPathPrefix": "/api/v1",
                                  "requestsPerMinute": 60,
                                  "responseTimeoutMs": 3000,
                                  "idempotencyEnabled": true,
                                  "allowedMethods": ["GET", "POST"],
                                  "headerRules": [
                                    {
                                      "direction": "REQUEST",
                                      "action": "SET",
                                      "headerName": "X-Gateway-Source",
                                      "headerValue": "gatekeeper"
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.configurationVersion").value(1))
                .andReturn();

        long routePk = objectMapper.readTree(createRouteRes.getResponse().getContentAsString()).get("id").asLong();

        // 6. Update route -> increments configurationVersion to 2 and stores snapshot
        mockMvc.perform(put("/api/routes/" + routePk)
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "routeId": "payments-v1",
                                  "name": "Payments API v2",
                                  "pathPattern": "/payments/**",
                                  "targetBaseUrl": "http://localhost:9000",
                                  "targetPathPrefix": "/api/v2",
                                  "requestsPerMinute": 120,
                                  "responseTimeoutMs": 4000,
                                  "idempotencyEnabled": true,
                                  "allowedMethods": ["GET", "POST", "PUT"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configurationVersion").value(2));

        mockMvc.perform(get("/api/routes/" + routePk + "/versions")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 7. Verify AOP audit trail persisted records
        mockMvc.perform(get("/api/audit")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)));
    }

    private String extractToken(MvcResult result) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("token").asText();
    }
}
