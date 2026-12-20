import { expect, test } from '@playwright/test'

const user = {
  id: 'user-1',
  email: 'member@example.com',
  fullName: 'E2E Member',
  role: 'USER',
}

const post = {
  id: 'post-1',
  groupId: null,
  authorId: user.id,
  name: user.fullName,
  handle: '@member',
  time: 'just now',
  avatar: '',
  images: [],
  content: 'A public post written by me',
  tag: 'Community post',
  likes: 0,
  comments: 0,
  shares: 0,
  likedByCurrentUser: false,
}

test("shows the current user's public posts on their profile", async ({ page }) => {
  const profileRequests = []

  await page.addInitScript((profileUser) => {
    localStorage.setItem('token', 'e2e-token')
    localStorage.setItem('user', JSON.stringify(profileUser))
  }, user)

  await page.route('**/api/**', async (route) => {
    const request = route.request()
    const path = new URL(request.url()).pathname.replace(/^\/api/, '')

    if (request.method() === 'GET' && path === `/profiles/${user.id}`) {
      profileRequests.push(path)
      return route.fulfill({
        json: {
          userId: user.id,
          fullName: user.fullName,
          posts: [post],
        },
      })
    }
    if (request.method() === 'GET' && path === '/notifications/unread-count') {
      return route.fulfill({ json: { unreadCount: 0 } })
    }

    return route.fulfill({
      status: 404,
      json: { error: { message: 'Unexpected E2E API request.' } },
    })
  })

  await page.goto('/profile')
  await page.getByRole('button', { name: 'Posts' }).click()

  await expect(page.getByText(post.content)).toBeVisible()
  expect(profileRequests).toEqual([`/profiles/${user.id}`])
})
