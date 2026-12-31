package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.IDeclarationReader;
import io.github.mightycode.mightylib.entities.IDeclaredState;

import java.util.function.BiFunction;

/** The reader of a declarable of the engine, from the function that makes its component and the one that keeps its state. */
final class KeepingReader<T extends EntityComponent> implements IDeclarationReader {
    private final IDeclarationReader maker;
    private final Class<T> type;
    private final BiFunction<T, DeclaredFields, IDeclaredState> keeper;

    /** @param type the class of the components made */
    KeepingReader(IDeclarationReader maker, Class<T> type, BiFunction<T, DeclaredFields, IDeclaredState> keeper) {
        this.maker = maker;
        this.type = type;
        this.keeper = keeper;
    }

    @Override
    public EntityComponent read(Entity entity, DeclaredFields fields) {
        return maker.read(entity, fields);
    }

    @Override
    public IDeclaredState keep(EntityComponent previous, DeclaredFields fields) {
        return keeper.apply(type.cast(previous), fields);
    }
}
