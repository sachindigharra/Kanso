import { createSlice, type PayloadAction } from '@reduxjs/toolkit'

interface UiState {
  /** Selected month (yyyy-MM) shared by lists and dashboards; empty means all months. */
  month: string
}

const initialState: UiState = { month: '' }

const uiSlice = createSlice({
  name: 'ui',
  initialState,
  reducers: {
    monthSelected(state, action: PayloadAction<string>) {
      state.month = action.payload
    },
  },
})

export const { monthSelected } = uiSlice.actions
export default uiSlice.reducer
