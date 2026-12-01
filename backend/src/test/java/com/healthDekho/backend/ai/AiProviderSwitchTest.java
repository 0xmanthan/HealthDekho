package com.healthDekho.backend.ai;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.bedrock.converse.BedrockProxyChatModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** AI_PROVIDER picks exactly one chat model: Bedrock by default, the local OpenAI-compatible server with "openai". */
class AiProviderSwitchTest {

    @Nested
    @SpringBootTest
    @ActiveProfiles({"dev", "test"})
    class ByDefault {

        @Autowired List<ChatModel> chatModels;

        @Test
        void usesBedrock() {
            assertThat(chatModels).singleElement().isInstanceOf(BedrockProxyChatModel.class);
        }
    }

    @Nested
    @SpringBootTest(properties = "AI_PROVIDER=openai")
    @ActiveProfiles({"dev", "test"})
    class WithLocalAi {

        @Autowired List<ChatModel> chatModels;

        @Test
        void usesTheOpenAiCompatibleServer() {
            assertThat(chatModels).singleElement().isInstanceOf(OpenAiChatModel.class);
        }
    }
}
