package fi.digitraffic.graphql.rail.config.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import graphql.GraphQLContext;
import graphql.Scalars;
import graphql.execution.AbortExecutionException;
import graphql.execution.ExecutionStepInfo;
import graphql.execution.ResultPath;
import graphql.schema.DataFetchingEnvironment;
import graphql.schema.DataFetchingEnvironmentImpl;
import jakarta.persistence.QueryTimeoutException;

public class ExceptionResolverTest {
    private final ExceptionResolver resolver = new ExceptionResolver();
    private final Logger logger = (Logger) LoggerFactory.getLogger(ExceptionResolver.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    public void setUp() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    public void tearDown() {
        logger.detachAppender(appender);
    }

    private static DataFetchingEnvironment env(final GraphQLContext context) {
        return DataFetchingEnvironmentImpl.newDataFetchingEnvironment()
            .graphQLContext(context)
            .executionStepInfo(ExecutionStepInfo.newExecutionStepInfo().type(Scalars.GraphQLString).path(ResultPath.rootPath()).build())
            .build();
    }

    @Test
    public void sameFailureForManyFieldsIsLoggedOncePerRequest() {
        final var context = GraphQLContext.newContext().build();
        final var timeout = new AbortExecutionException(new QueryTimeoutException("Statement cancelled due to timeout"));
        final var other = new AbortExecutionException(new IllegalStateException("boom"));

        for (int i = 0; i < 100; i++) {
            resolver.resolveToSingleError(timeout, env(context));
            resolver.resolveToSingleError(other, env(context));
        }

        assertEquals(List.of(Level.WARN, Level.ERROR), appender.list.stream().map(ILoggingEvent::getLevel).toList());

        resolver.resolveToSingleError(timeout, env(GraphQLContext.newContext().build()));
        assertEquals(3, appender.list.size());
    }
}
