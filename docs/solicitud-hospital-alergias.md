# HISS: datos que necesitamos para la alerta de alergias

28 de diciembre de 2026

Necesitamos que farmacia prepare, y que un médico apruebe, dos listas: el formulario real de medicamentos y los grupos de alergia de cada uno. Sin ellas, HISS no puede avisar, por ejemplo, de que la amoxicilina es una penicilina.

## Qué hace la alerta hoy

Al prescribir, HISS compara el nombre del medicamento con las alergias a medicamentos registradas del paciente. Solo compara nombres:

- Una alergia a «penicilina» **no** avisa al prescribir amoxicilina.
- No reconoce nombres comerciales ni errores de escritura.
- Avisa, pero no impide guardar.

**Que no aparezca un aviso no significa que el medicamento sea seguro.** Mientras tanto, quien prescribe debe revisar las alergias del paciente.

## 1. Formulario de medicamentos

El sistema contiene hoy 28 medicamentos de muestra. Debe reemplazarse por el formulario del hospital antes de usarlo para prescribir. Por cada presentación:

| Dato | Ejemplo |
|---|---|
| Código del hospital | (el que usen) |
| Nombre genérico | Haloperidol |
| Nombres comerciales | (los que usen) |
| Forma farmacéutica | Ampolla |
| Concentración | 5 mg/mL |
| Vía de administración | Intramuscular |
| ¿Es psicotrópico? | Sí / No |
| ¿Requiere receta especial? | Sí / No |

## 2. Grupos de alergia

Los grupos que deben avisar juntos y los medicamentos de cada uno. Un medicamento puede estar en varios grupos o en ninguno. La fila siguiente solo muestra el formato; el contenido lo define el hospital.

| Grupo de alergia | Medicamentos del formulario | Otros grupos que también deben avisar |
|---|---|---|
| Penicilinas | Amoxicilina, … | (a definir) |

El grupo terapéutico no sirve para esto: indica para qué se usa el medicamento, no con qué otros comparte una alergia.

## 3. Decisiones

1. ¿Quién aprueba la lista de grupos y quién la mantiene al día?
2. Si la alergia registrada es grave, ¿se debe pedir un motivo por escrito para prescribir de todos modos? Proponemos que sí.
3. ¿Algún caso debe impedir la prescripción, y no solo avisar? Proponemos que ninguno.
4. ¿Se revisarán las alergias ya registradas como texto libre para pasarlas a la nueva lista?

## Cómo enviarlo

Una hoja de cálculo con una pestaña por lista es suficiente. Por favor, incluyan el nombre y el cargo de quien la aprobó, y la fecha.
