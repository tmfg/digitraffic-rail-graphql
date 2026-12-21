package fi.digitraffic.graphql.rail.config.graphql;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import graphql.GraphQLError;
import graphql.execution.AbortExecutionException;
import graphql.schema.DataFetchingEnvironment;
import jakarta.persistence.QueryTimeoutException;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.hibernate.query.sqm.PathElementException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.stereotype.Component;

@Component
public class ExceptionResolver extends DataFetcherExceptionResolverAdapter {
    private final Logger log = LoggerFactory.getLogger(this.getClass());

    private static final String ERROR_IN_QUERY = "Error in query";
    private static final String LOGGED_EXCEPTIONS_KEY = ExceptionResolver.class.getName() + ".loggedExceptions";

    @Override
    protected GraphQLError resolveToSingleError(final Throwable ex, final DataFetchingEnvironment env) {
        if(ex instanceof AbortExecutionException aee) {
            logOncePerRequest(aee, env);

            return GraphQLError.newError().message(getErrorMessage(aee)).build();
        }

        return super.resolveToSingleError(ex, env);
    }

    /**
     * One failed batch query fails the field for every parent object in the batch with the same exception,
     * so without this a single timeout would be logged hundreds of times.
     */
    private void logOncePerRequest(final AbortExecutionException ex, final DataFetchingEnvironment env) {
        final Set<Throwable> logged = env.getGraphQlContext().computeIfAbsent(LOGGED_EXCEPTIONS_KEY,
            k -> Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>())));

        if(!logged.add(ExceptionUtils.getRootCause(ex))) {
            return;
        }

        final var timeout = ExceptionUtils.throwableOfType(ex, QueryTimeoutException.class);

        if(timeout != null) {
            log.warn("method=resolveToSingleError Query timeout path={} message={}", env.getExecutionStepInfo().getPath(),
                ExceptionUtils.getRootCauseMessage(timeout));
        } else {
            log.error("method=resolveToSingleError Exception from query", ex);
        }
    }

    private String getErrorMessage(final Exception ex) {
        final var pee = ExceptionUtils.throwableOfType(ex, PathElementException.class);

        if(pee != null) {
            return pee.getMessage();
        }

        return ERROR_IN_QUERY;
    }
}
