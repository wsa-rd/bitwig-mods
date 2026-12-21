"""Document building blocks for Shape (Bitwig 6.1.7 class and field ids)."""
from __future__ import annotations

from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from paths import BLUEPRINT  # noqa: E402

sys.path[:0] = [str(BLUEPRINT), str(BLUEPRINT / "scripts"), str(BLUEPRINT / "tools/nitro_ast/src")]

from devices.common.panel_helpers import obj, value as v  # noqa: E402

# numeric_unit ids (bitwig.jar ge): NONE 0, PERCENT 1, SECONDS 3 (shown in ms below 1 s), DEGREES 15, MILLISECONDS 18
UNIT_NONE, UNIT_PERCENT, UNIT_SECONDS, UNIT_DEGREES, UNIT_MS = 0, 1, 3, 15, 18
# numeric_domain ids (bitwig.jar gd): LINEAR 0, LOG10 3, LOG 7. With a non-linear domain Bitwig stores min,
# max, default and value IN the domain (LOG10: log10 of the value) and maps the knob linearly between min and
# max there; the unit formatter converts back for display (Segments' LAG is stored as -2.0 = 10 ms).
DOMAIN_LINEAR, DOMAIN_LOG10, DOMAIN_LOG = 0, 3, 7


def owned(*objects):
    return [{"Object": item} for item in objects]


def settings(connections=(), polyphonic=False):
    desktop = obj(17, "desktop_settings", {
        "x#17": v("Byte", 0), "y#18": v("Byte", 0), "color#19": v("Color", [0.5, 0.5, 0.5, 1.0]),
    })
    return v("Object", obj(236, "component_settings", {
        "desktop_settings#612": v("Object", desktop),
        "inport_connections#614": v("ObjectList", list(connections)),
        "is_polyphonic#615": v("Bool", polyphonic),
    }))


def layout(x, y, width, height):
    return v("Object", obj(1694, "grid_panel_item_layout_settings", {
        "width#6217": v("Byte", width), "height#6218": v("Byte", height),
        "x#6215": v("Byte", x), "y#6216": v("Byte", y),
    }))


def item_base(x, y, width, height, tooltip=""):
    return {
        "layout_settings#6226": layout(x, y, width, height),
        "is_visible#6309": v("Bool", True), "is_enabled#6310": v("Bool", True),
        "tooltip_text#6867": v("String", tooltip), "help_id#10543": v("String", ""),
        "help_location#10546": v("Byte", 0),
    }


def decimal(name, identifier, minimum, maximum, default, unit=UNIT_NONE, digits=2, short=None,
            domain=DOMAIN_LINEAR):
    # value_origin (bitwig.jar gi): MIN 0, MAX 1, CENTER 2, DEFAULT 3: where the knob's arc starts. A log
    # domain stores negative values for small amounts, so only a linear range across 0 is centered.
    origin = 2 if domain == DOMAIN_LINEAR and minimum < 0 < maximum else 0
    value_type = obj(123, "decimal_value_type", {
        "min#292": v("Double", float(minimum)), "max#293": v("Double", float(maximum)),
        "default_value#891": v("Double", float(default)), "domain#294": v("Byte", domain),
        "engine_domain#295": v("Byte", 0), "value_origin#3014": v("Byte", origin),
        "pixel_step_size#1988": v("Double", -1.0), "unit#296": v("Byte", unit),
        "#297": v("Byte", digits), "parameter_smoothing#4433": v("Bool", False),
        "allow_automation_curves#4434": v("Bool", True),
    })
    return obj(289, "decimal_value_atom", {
        "settings#6194": settings(), "channel_count#607": v("Byte", 0), "oversampling#608": v("Byte", 0),
        "name#374": v("String", name), "short_name#821": v("String", short or name),
        "preset_identifier#701": v("String", identifier), "modulations_to_ignore#3826": v("String", ""),
        "value_type#702": v("Object", value_type), "value#712": v("Double", float(default)),
        "allow_automation#7489": v("Bool", True), "allow_modulation#7490": v("Bool", True),
    })


def indexed(name, identifier, items, default=0, short=None):
    value_type = obj(155, "indexed_value_type", {
        "items#393": v("ObjectList", owned(*(obj(258, "indexed_value_item", {
            "id#650": v("Byte", index), "name#651": v("String", label), "icon#9823": v("String", ""),
            "description#9824": v("String", ""), "deprecated#10795": v("Bool", False),
        }) for index, label in enumerate(items)))),
        "default_value#6958": v("Byte", default), "is_periodic#16667": v("Bool", False),
    })
    return obj(180, "indexed_value_atom", {
        "settings#6194": settings(), "channel_count#607": v("Byte", 0), "oversampling#608": v("Byte", 0),
        "preset_identifier#701": v("String", identifier), "name#374": v("String", name),
        "short_name#821": v("String", short or name), "should_inherit_name#10561": v("Bool", False),
        "value_type#702": v("Object", value_type), "allow_automation#7489": v("Bool", True),
        "allow_modulation#7490": v("Bool", False), "value#457": v("Byte", default),
    })


def boolean(name, identifier, default=False, short=None):
    value_type = obj(198, "boolean_value_type", {
        "icon_name#4755": v("String", ""), "default_value#6957": v("Bool", default),
    })
    return obj(87, "boolean_value_atom", {
        "settings#6194": settings(), "channel_count#607": v("Byte", 0), "oversampling#608": v("Byte", 0),
        "preset_identifier#701": v("String", identifier), "name#374": v("String", name),
        "short_name#821": v("String", short or name), "should_inherit_name#10561": v("Bool", False),
        "value_type#702": v("Object", value_type), "allow_automation#7489": v("Bool", True),
        "allow_modulation#7490": v("Bool", False), "value#210": v("Bool", default),
    })


def port_info(port: dict) -> dict:
    return {"Object": obj(2428, "nitro_port_info", {
        "name#8557": v("String", port["name#8557"]), "desc#8558": v("String", ""),
        "channel_count#8559": v("Byte", port["channel_count#8559"]), "index#8560": v("Byte", port["index#8560"]),
        "kind#8561": v("Byte", port["kind#8561"]), "is_input#8562": v("Bool", port["is_input#8562"]),
        "is_double_precision#10071": v("Bool", port["is_double_precision#10071"]),
        "is_compressed_mask#8563": v("Int32", 16777215), "is_compressable#8564": v("Bool", False),
        "event_size#8565": v("Byte", port["event_size#8565"]), "event_type#8566": v("String", port["event_type#8566"]),
    })}


def nitro_atom(binary: bytes, ports: dict, connections: list, polyphonic=False) -> dict:
    inputs, outputs = ports[True], ports[False]
    if len(inputs) != len(connections):
        raise ValueError(f"{len(inputs)} Nitro inputs but {len(connections)} connections")
    return obj(1721, "nitro_atom", {
        "settings#6194": settings(connections, polyphonic),
        "channel_count#607": v("Byte", 0), "oversampling#608": v("Byte", 0),
        "code_path#11357": v("String", ""), "code_storage#10421": v("ByteArray", [0, *binary]),
        "is_code_storage_binary_ast#14616": v("Bool", True), "use_code_path#11360": v("Bool", False),
        "fft_order#6567": v("Byte", 0),
        "nitro_inputs#15756": v("ObjectList", [port_info(p) for p in inputs]),
        "nitro_outputs#15757": v("ObjectList", [port_info(p) for p in outputs]),
    })


def proxy(port_class, port_name, extra):
    fields = {
        "name#498": v("String", ""), "description#4741": v("String", ""),
        "decorated_name#499": v("String", ""), "is_inport#500": v("Bool", True),
        "is_optional#1384": v("Bool", False), "exclude_from_graph#7174": v("Bool", False), **extra,
    }
    return obj(154, "proxy_in_port_component", {
        "settings#6194": settings(), "port#301": v("Object", obj(port_class, port_name, fields)),
    })


def check_read_order(body: dict) -> None:
    """Bitwig resolves references while reading, in field order: a reference
    must name an object whose reading has already started."""
    started = 0

    def visit(item):
        nonlocal started
        started += 1
        for entry in item.get("fields", {}).values():
            kind, data = entry.get("type"), entry.get("value")
            if kind == "Object" and isinstance(data, dict):
                visit(data)
            elif kind == "ObjectRef" and int(data) > started:
                raise ValueError(f"forward reference to object {data} (read so far: {started})")
            elif kind == "ObjectList":
                for element in data:
                    if "Object" in element:
                        visit(element["Object"])
                    elif int(element["ObjectRef"]) > started:
                        raise ValueError(f"forward reference to object {element['ObjectRef']} (read so far: {started})")

    visit(body)


