package hireline.platform.embeddings.jooq

import hireline.platform.embeddings.Embedding
import java.sql.SQLFeatureNotSupportedException
import java.sql.Types
import org.jooq.Binding
import org.jooq.BindingGetResultSetContext
import org.jooq.BindingGetSQLInputContext
import org.jooq.BindingGetStatementContext
import org.jooq.BindingRegisterContext
import org.jooq.BindingSQLContext
import org.jooq.BindingSetSQLOutputContext
import org.jooq.BindingSetStatementContext
import org.jooq.Converter
import org.jooq.conf.ParamType
import org.jooq.impl.DSL

class EmbeddingBinding : Binding<Any, Embedding> {
    private val embeddingConverter = EmbeddingConverter()

    override fun converter(): Converter<Any, Embedding> = embeddingConverter

    override fun sql(ctx: BindingSQLContext<Embedding>) {
        if (ctx.render().paramType() == ParamType.INLINED) {
            val formatted = ctx.value()?.let(embeddingConverter::format)
            ctx.render().visit(DSL.inline(formatted)).sql("::vector")
        } else {
            ctx.render().sql(ctx.variable()).sql("::vector")
        }
    }

    override fun register(ctx: BindingRegisterContext<Embedding>) {
        ctx.statement().registerOutParameter(ctx.index(), Types.OTHER)
    }

    override fun set(ctx: BindingSetStatementContext<Embedding>) {
        val converted = embeddingConverter.to(ctx.value())
        if (converted == null) {
            ctx.statement().setNull(ctx.index(), Types.OTHER)
        } else {
            ctx.statement().setObject(ctx.index(), converted)
        }
    }

    override fun set(ctx: BindingSetSQLOutputContext<Embedding>) {
        throw SQLFeatureNotSupportedException()
    }

    override fun get(ctx: BindingGetResultSetContext<Embedding>) {
        ctx.value(embeddingConverter.from(ctx.resultSet().getObject(ctx.index())))
    }

    override fun get(ctx: BindingGetStatementContext<Embedding>) {
        ctx.value(embeddingConverter.from(ctx.statement().getObject(ctx.index())))
    }

    override fun get(ctx: BindingGetSQLInputContext<Embedding>) {
        throw SQLFeatureNotSupportedException()
    }
}
