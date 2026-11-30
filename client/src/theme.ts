import { alpha, createTheme, darken, type PaletteMode } from '@mui/material/styles'
import { stla } from './design/colors'

/** Kanso theme on the Stellantis identity: Stellantis Blue, Encode Sans Expanded, Mint/Orange/Tangerine accents. */
export function buildTheme(mode: PaletteMode) {
  const dark = mode === 'dark'
  const divider = dark ? alpha(stla.white, 0.14) : alpha(stla.anthracite, 0.12)

  return createTheme({
    palette: {
      mode,
      primary: { main: dark ? stla.lightBlue : stla.blue },
      secondary: { main: stla.mint },
      success: { main: dark ? stla.mint : darken(stla.mint, 0.12) },
      warning: { main: stla.orange },
      error: { main: stla.tangerine },
      info: { main: dark ? stla.lightBlue : stla.blue2 },
      background: {
        default: dark ? darken(stla.anthracite, 0.4) : stla.grey50,
        paper: dark ? stla.anthracite : stla.white,
      },
      text: {
        primary: dark ? stla.white : stla.anthracite,
        secondary: dark ? stla.grey300 : stla.grey700,
      },
      divider,
    },
    shape: { borderRadius: 12 },
    typography: {
      fontFamily: '"Encode Sans Expanded", sans-serif',
      // The expanded face is wide, so the base size is a little smaller than the MUI default.
      fontSize: 13,
      h4: { fontWeight: 700 },
      h5: { fontWeight: 700 },
      h6: { fontWeight: 600 },
      subtitle1: { fontWeight: 600 },
      subtitle2: { fontWeight: 600 },
      button: { textTransform: 'none', fontWeight: 600 },
    },
    components: {
      MuiCssBaseline: { styleOverrides: { body: { WebkitFontSmoothing: 'antialiased' } } },
      MuiPaper: { defaultProps: { variant: 'outlined' }, styleOverrides: { root: { backgroundImage: 'none' } } },
      MuiButton: {
        defaultProps: { disableElevation: true },
        styleOverrides: { root: { borderRadius: 10 }, sizeMedium: { paddingInline: 16 } },
      },
      MuiIconButton: { styleOverrides: { root: { borderRadius: 10 } } },
      MuiTextField: { defaultProps: { size: 'small', fullWidth: true } },
      MuiOutlinedInput: { styleOverrides: { root: { borderRadius: 10 } } },
      MuiChip: { styleOverrides: { root: { borderRadius: 8, fontWeight: 600 } } },
      MuiTab: { styleOverrides: { root: { textTransform: 'none', fontWeight: 600, minHeight: 44 } } },
      MuiTabs: { styleOverrides: { root: { minHeight: 44 }, indicator: { height: 3, borderRadius: 3 } } },
      MuiTableCell: {
        styleOverrides: {
          root: { borderColor: divider },
          head: ({ theme }) => ({
            fontWeight: 600,
            fontSize: 11,
            letterSpacing: '0.05em',
            textTransform: 'uppercase' as const,
            whiteSpace: 'nowrap' as const,
            color: theme.palette.text.secondary,
            backgroundColor: theme.palette.mode === 'dark' ? alpha(stla.white, 0.04) : stla.grey50,
          }),
        },
      },
      MuiTableRow: { styleOverrides: { root: { '&:last-child td': { borderBottom: 0 } } } },
      MuiDrawer: { styleOverrides: { paper: { borderRight: 'none' } } },
      MuiTooltip: { styleOverrides: { tooltip: { borderRadius: 8, fontSize: 12 } } },
      MuiDialog: { styleOverrides: { paper: { borderRadius: 16 } } },
      MuiLinearProgress: { styleOverrides: { root: { borderRadius: 999 } } },
    },
  })
}
