package com.devmate.knowledge.retrieval;

import com.devmate.knowledge.config.RetrievalProperties;
import com.devmate.knowledge.embedding.EmbeddingProvider;
import com.devmate.knowledge.entity.KnowledgeChunk;
import com.devmate.knowledge.entity.KnowledgeDocument;
import com.devmate.knowledge.mapper.CodeReferenceMapper;
import com.devmate.knowledge.mapper.KnowledgeChunkMapper;
import com.devmate.knowledge.mapper.KnowledgeDocumentMapper;
import com.devmate.knowledge.service.ProjectUnderstandingReportService;
import com.devmate.knowledge.vector.VectorRetrievalService;
import com.devmate.project.dto.ProjectResponse;
import com.devmate.project.entity.Project;
import com.devmate.project.service.ProjectService;
import com.devmate.user.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EvaluationTopicIsolationTest {
    @Test
    void fixedEvaluationIgnoresMutableGuideHintsWhileInteractiveSearchStillUsesThem() {
        ProjectService projects = mock(ProjectService.class);
        KnowledgeChunkMapper chunks = mock(KnowledgeChunkMapper.class);
        KnowledgeDocumentMapper documents = mock(KnowledgeDocumentMapper.class);
        CodeReferenceMapper references = mock(CodeReferenceMapper.class);
        VectorRetrievalService vectors = mock(VectorRetrievalService.class);
        ProjectUnderstandingReportService reports = mock(ProjectUnderstandingReportService.class);
        Project project = new Project(); project.setId(1L); project.setCurrentRevision("revision");
        when(projects.getProject(1L)).thenReturn(ProjectResponse.from(project));
        KnowledgeDocument document = new KnowledgeDocument(); document.setId(2L);
        document.setFilePath("login.ts"); document.setSourceKind("SOURCE_CODE");
        KnowledgeChunk chunk = new KnowledgeChunk(); chunk.setId(3L); chunk.setProjectId(1L);
        chunk.setDocumentId(2L); chunk.setRevision("revision"); chunk.setChunkType("METHOD");
        chunk.setSymbolName("login"); chunk.setContent("function login() {}"); chunk.setContentHash("hash");
        chunk.setStartLine(1); chunk.setEndLine(1);
        when(chunks.selectList(any())).thenReturn(List.of(chunk));
        when(documents.selectBatchIds(any())).thenReturn(List.of(document));
        when(vectors.currentProvider()).thenReturn(mock(EmbeddingProvider.class));
        var service = new ContextRetrievalService(projects, chunks, documents, references,
                new LexicalGraphRanker(), new HybridRetrievalRanker(), vectors, new RetrievalProperties(), reports);
        var command = new RetrievalSearchCommand("login flow", "revision", List.of(), 3, 500, RetrievalMode.LEXICAL);
        var previous = SecurityContextHolder.getContext();
        try {
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(new UsernamePasswordAuthenticationToken(new AuthenticatedUser(7L, "test"), null, List.of()));
            SecurityContextHolder.setContext(context);
            service.search(1L, command);
            verify(reports).conversationSeeds(1L, "revision", "login flow");
            clearInvocations(reports);
            var result = service.searchForEvaluation(1L, command);
            assertThat(result.hits()).hasSize(1);
            verifyNoInteractions(reports);
        } finally { SecurityContextHolder.setContext(previous); }
    }
}
