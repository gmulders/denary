package io.github.gmulders.denary

/**
 * Marks a public declaration as something IEEE 754-2019 defines, and says where.
 *
 * We aim to provide all the operations of the standard. Using these tags we
 * keep track of that. Every public declaration carries either this tag or
 * [Extension], and the build fails when one carries neither. The build also
 * checks each clause and operation name against the standard. Lastly the tags
 * are useful for generating documentation.
 *
 * The first clause in the vararg is the one that defines the operation. Later
 * clauses hold further rules for it, for example: the round-to-integral family
 * lists 5.3.1 and then 5.9.
 *
 * [operations] names the IEEE operations this declaration provides. Leave it
 * empty when the declaration has the IEEE name itself. Fill it in when the
 * Kotlin name differs, or when one function covers several IEEE operations.
 *
 * Source-retained and internal, because only the build-time check reads it.
 *
 * @param clauses the IEEE 754-2019 clauses, the defining one first.
 * @param operations the IEEE operation names, when they differ from the Kotlin name.
 */
@Retention(AnnotationRetention.SOURCE)
@Target(
    AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.PROPERTY_GETTER,
    AnnotationTarget.CLASS,
)
internal annotation class Ieee754(vararg val clauses: String, val operations: Array<String> = [])

/**
 * Marks a public declaration as a library extra that IEEE 754-2019 does not define.
 *
 * That covers the Kotlin glue such as `equals`, some operators, the handy
 * constants such as [Decimal128.ONE], and the three signals that report on the
 * representation.
 */
@Retention(AnnotationRetention.SOURCE)
@Target(
    AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.PROPERTY_GETTER,
    AnnotationTarget.CLASS,
)
internal annotation class Extension
