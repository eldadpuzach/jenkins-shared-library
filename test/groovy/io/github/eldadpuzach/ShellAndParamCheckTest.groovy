package io.github.eldadpuzach

import static org.junit.jupiter.api.Assertions.*

import org.junit.jupiter.api.Test

class ShellAndParamCheckTest {

    // Shell.quote

    @Test
    void plainWordsAreNotQuoted() {
        assertEquals('abc', Shell.quote('abc'))
        assertEquals('registry.example.com/team/app:1.0', Shell.quote('registry.example.com/team/app:1.0'))
        assertEquals('KEY=value', Shell.quote('KEY=value'))
        assertEquals('42', Shell.quote(42))
    }

    @Test
    void specialCharactersAreQuoted() {
        assertEquals("''", Shell.quote(''))
        assertEquals("'two words'", Shell.quote('two words'))
        assertEquals("'a;rm -rf /'", Shell.quote('a;rm -rf /'))
        assertEquals("'\$(id)'", Shell.quote('$(id)'))
    }

    @Test
    void singleQuotesAreEscaped() {
        assertEquals("'it'\"'\"'s'", Shell.quote("it's"))
    }

    // ParamCheck

    @Test
    void unknownParametersAreListedSorted() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException) {
            ParamCheck.requireOnlyKnown('demo', [zeta: 1, alpha: 2, ok: 3], ['ok'])
        }
        assertTrue(e.message.startsWith('demo: unknown parameter(s): alpha, zeta'))
        ParamCheck.requireOnlyKnown('demo', [ok: 1], ['ok'])
    }

    @Test
    void requireStringTrimsAndRejectsEmptyOrWrongType() {
        assertEquals('x', ParamCheck.requireString('demo', [name: ' x '], 'name'))
        assertThrows(IllegalArgumentException) { ParamCheck.requireString('demo', [:], 'name') }
        assertThrows(IllegalArgumentException) { ParamCheck.requireString('demo', [name: '  '], 'name') }
        assertThrows(IllegalArgumentException) { ParamCheck.requireString('demo', [name: 5], 'name') }
    }

    @Test
    void optionalStringUsesDefaultOnlyWhenMissing() {
        assertEquals('dflt', ParamCheck.optionalString('demo', [:], 'name', 'dflt'))
        assertNull(ParamCheck.optionalString('demo', [:], 'name', null))
        assertThrows(IllegalArgumentException) { ParamCheck.optionalString('demo', [name: ''], 'name', 'dflt') }
    }

    @Test
    void optionalBooleanAcceptsBooleansAndTrueFalseStrings() {
        assertTrue(ParamCheck.optionalBoolean('demo', [:], 'flag', true))
        assertFalse(ParamCheck.optionalBoolean('demo', [flag: false], 'flag', true))
        assertTrue(ParamCheck.optionalBoolean('demo', [flag: ' TRUE '], 'flag', false))
        assertFalse(ParamCheck.optionalBoolean('demo', [flag: 'false'], 'flag', true))
        assertThrows(IllegalArgumentException) { ParamCheck.optionalBoolean('demo', [flag: 'yes'], 'flag', false) }
        assertThrows(IllegalArgumentException) { ParamCheck.optionalBoolean('demo', [flag: 1], 'flag', false) }
    }

    @Test
    void optionalListAcceptsListOrSingleString() {
        assertEquals([], ParamCheck.optionalList('demo', [:], 'items'))
        assertEquals(['a'], ParamCheck.optionalList('demo', [items: 'a'], 'items'))
        assertEquals(['a', 'b'], ParamCheck.optionalList('demo', [items: [' a ', 'b']], 'items'))
        assertThrows(IllegalArgumentException) { ParamCheck.optionalList('demo', [items: ['a', '']], 'items') }
        assertThrows(IllegalArgumentException) { ParamCheck.optionalList('demo', [items: ['a', 1]], 'items') }
        assertThrows(IllegalArgumentException) { ParamCheck.optionalList('demo', [items: [a: 1]], 'items') }
    }

    @Test
    void optionalMapRejectsOtherTypes() {
        assertEquals([:], ParamCheck.optionalMap('demo', [:], 'm'))
        assertEquals([a: 1], ParamCheck.optionalMap('demo', [m: [a: 1]], 'm'))
        assertThrows(IllegalArgumentException) { ParamCheck.optionalMap('demo', [m: 'x'], 'm') }
    }

    @Test
    void matchesNamesTheParameterAndHint() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException) {
            ParamCheck.matches('demo', 'port', 'abc', '^[0-9]+$', 'digits only')
        }
        assertTrue(e.message.contains("'port'"))
        assertTrue(e.message.contains('digits only'))
        ParamCheck.matches('demo', 'port', '80', '^[0-9]+$', 'digits only')
    }
}
