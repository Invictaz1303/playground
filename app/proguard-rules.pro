# kotlinx.serialization ships its own consumer rules (1.5+), which keep the generated
# serializers of every @Serializable class. These lines only cover what R8 needs to see
# the annotations they rely on.
-keepattributes *Annotation*, InnerClasses, Signature

# DieType is serialized through a hand-written serializer object referenced from an annotation.
-keep class com.toytao.dice.core.DieTypeSerializer { *; }
