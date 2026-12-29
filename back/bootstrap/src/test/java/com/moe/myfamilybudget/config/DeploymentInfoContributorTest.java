package com.moe.myfamilybudget.config;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.info.Info;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class DeploymentInfoContributorTest {

    @Test
    @SuppressWarnings("unchecked")
    void contributesOnlyDeploymentMode() {
        DeploymentProperties properties = new DeploymentProperties();
        properties.setMode(DeploymentMode.MULTI_USER);
        DeploymentInfoContributor contributor = new DeploymentInfoContributor(properties);

        Info.Builder builder = new Info.Builder();
        contributor.contribute(builder);
        Info info = builder.build();

        Map<String, Object> deployment = (Map<String, Object>) info.getDetails().get("deployment");
        assertNotNull(deployment);
        assertEquals(Map.of("mode", "MULTI_USER"), deployment);
        assertEquals(1, info.getDetails().size());
    }
}
