package com.ozerler.marble.web;

import java.util.Set;

import org.springframework.stereotype.Component;
import org.thymeleaf.context.IExpressionContext;
import org.thymeleaf.dialect.AbstractDialect;
import org.thymeleaf.dialect.IExpressionObjectDialect;
import org.thymeleaf.expression.IExpressionObjectFactory;

/**
 * Exposes {@link NotesHtml} to templates as {@code #notes}. Thymeleaf runs {@code th:utext} in restricted mode,
 * which forbids static type references and bean references, so note rendering is offered as an expression object.
 */
@Component
public class NotesDialect extends AbstractDialect implements IExpressionObjectDialect {

    /** Name templates use to reach the renderer: {@code #notes.render(value)}. */
    public static final String EXPRESSION_NAME = "notes";

    private static final String DIALECT_NAME = "Notes";

    private final IExpressionObjectFactory factory;

    public NotesDialect(NotesHtml notesHtml) {
        super(DIALECT_NAME);
        this.factory = new IExpressionObjectFactory() {
            @Override
            public Set<String> getAllExpressionObjectNames() {
                return Set.of(EXPRESSION_NAME);
            }

            @Override
            public Object buildObject(IExpressionContext context, String expressionObjectName) {
                return notesHtml;
            }

            @Override
            public boolean isCacheable(String expressionObjectName) {
                return true;
            }
        };
    }

    @Override
    public IExpressionObjectFactory getExpressionObjectFactory() {
        return factory;
    }
}
