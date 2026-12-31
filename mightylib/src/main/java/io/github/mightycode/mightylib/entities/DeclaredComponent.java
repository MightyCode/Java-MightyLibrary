package io.github.mightycode.mightylib.entities;

/** A component made by the declaration of a script, with what a reload needs to give its state to the next one. */
final class DeclaredComponent {
    final ScriptDeclarable declarable;
    final DeclaredFields fields;
    final EntityComponent component;
    // Once replaced; null for nothing kept
    private IDeclaredState state;

    DeclaredComponent(ScriptDeclarable declarable, DeclaredFields fields, EntityComponent component) {
        this.declarable = declarable;
        this.fields = fields;
        this.component = component;
    }

    // Before the component leaves its entity
    void keepState() {
        state = declarable.reader().keep(component, fields);
    }

    // The state kept given to the component of this name of the next declaration; nothing for another class (a reader
    // may make one or another)
    void giveStateTo(DeclaredComponent next) {
        if (state != null && component.getClass() == next.component.getClass())
            state.restore(next.component, next.fields);
    }

    boolean isNamedAs(DeclaredComponent other) {
        return declarable.name().equals(other.declarable.name());
    }
}
