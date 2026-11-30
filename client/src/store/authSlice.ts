import { createSlice, type PayloadAction } from '@reduxjs/toolkit'
import { tokenStorage } from '../api/http'
import type { User } from '../api/types'

interface AuthState {
  user: User | null
  token: string | null
}

const initialState: AuthState = { user: null, token: tokenStorage.get() }

const authSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    signedIn(state, action: PayloadAction<{ user: User; token: string }>) {
      state.user = action.payload.user
      state.token = action.payload.token
      tokenStorage.set(action.payload.token)
    },
    userLoaded(state, action: PayloadAction<User>) {
      state.user = action.payload
    },
    signedOut(state) {
      state.user = null
      state.token = null
      tokenStorage.clear()
    },
  },
})

export const { signedIn, userLoaded, signedOut } = authSlice.actions
export default authSlice.reducer
