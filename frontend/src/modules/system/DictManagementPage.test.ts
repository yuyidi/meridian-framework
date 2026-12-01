import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';
import DataTable from '@/components/business/DataTable.vue';
import DataToolbar from '@/components/business/DataToolbar.vue';
import PageHeader from '@/components/business/PageHeader.vue';
import PaginationBar from '@/components/business/PaginationBar.vue';
import StateMessage from '@/components/business/StateMessage.vue';
import StatusBadge from '@/components/business/StatusBadge.vue';
import { useToast } from '@/lib/toast';
import {
  createDictItem,
  createDictType,
  deleteDictItem,
  deleteDictType,
  loadDictItems,
  loadDictTypes,
  updateDictItem,
  updateDictType,
} from '@/api/system/dict';
import type { DictItemResponse, DictTypeResponse, PageResult } from '@/api/system/types';
import { usePermissionStore } from '@/stores/permission-store';
import DictManagementPage from './DictManagementPage.vue';

vi.mock('@/api/system/dict', () => ({
  loadDictTypes: vi.fn(),
  createDictType: vi.fn(),
  updateDictType: vi.fn(),
  deleteDictType: vi.fn(),
  loadDictItems: vi.fn(),
  createDictItem: vi.fn(),
  updateDictItem: vi.fn(),
  deleteDictItem: vi.fn(),
  loadDictOptions: vi.fn(),
}));

const dictType: DictTypeResponse = {
  id: '10',
  code: 'gender',
  name: '性别',
  status: 1,
  remark: 'Global gender dictionary',
  itemCount: 2,
  createdAt: '2026-11-25T10:00:00',
};

const secondDictType: DictTypeResponse = {
  id: '11',
  code: 'user-status',
  name: '用户状态',
  status: 1,
  remark: 'User status options',
  itemCount: 1,
  createdAt: '2026-11-25T11:00:00',
};

const dictItem: DictItemResponse = {
  id: '20',
  typeId: '10',
  label: '男',
  value: 'MALE',
  sort: 1,
  status: 1,
  remark: 'Male option',
};

const secondDictItem: DictItemResponse = {
  id: '21',
  typeId: '11',
  label: '女',
  value: 'FEMALE',
  sort: 1,
  status: 1,
  remark: 'Female option',
};

function createDeferredPage<T>(): {
  promise: Promise<PageResult<T>>;
  resolve: (value: PageResult<T>) => void;
} {
  let resolve!: (value: PageResult<T>) => void;
  const promise = new Promise<PageResult<T>>((resolvePage) => {
    resolve = resolvePage;
  });
  return { promise, resolve };
}

const FormDrawerStub = defineComponent({
  props: {
    open: { type: Boolean, required: true },
    title: { type: String, required: true },
    saving: { type: Boolean, default: false },
    formTestId: { type: String, default: undefined },
  },
  emits: ['close', 'submit'],
  template: `
    <div v-if="open" data-testid="form-drawer">
      <p data-testid="form-title">{{ title }}</p>
      <form :data-testid="formTestId" @submit.prevent="$emit('submit')">
        <slot />
      </form>
    </div>
  `,
});

const ConfirmDialogStub = defineComponent({
  props: {
    open: { type: Boolean, required: true },
    title: { type: String, required: true },
    description: { type: String, default: '' },
    confirmText: { type: String, default: 'Confirm' },
    danger: { type: Boolean, default: false },
  },
  emits: ['confirm', 'cancel'],
  template: `
    <div v-if="open" data-testid="confirm-dialog">
      <p data-testid="confirm-title">{{ title }}</p>
      <p data-testid="confirm-description">{{ description }}</p>
      <button type="button" data-testid="confirm-accept" @click="$emit('confirm')">
        {{ confirmText }}
      </button>
    </div>
  `,
});

const fullPermissions = [
  'system:dict:list',
  'system:dict:create',
  'system:dict:update',
  'system:dict:delete',
  'system:dict-item:list',
  'system:dict-item:create',
  'system:dict-item:update',
  'system:dict-item:delete',
];

function mountDictPage(
  permissions: string[] = fullPermissions,
  roles: string[] = ['SUPER_ADMIN'],
): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  usePermissionStore().setAuthorizationData([], permissions, roles);

  return mount(DictManagementPage, {
    global: {
      plugins: [pinia],
      stubs: {
        FormDrawer: FormDrawerStub,
        ConfirmDialog: ConfirmDialogStub,
      },
    },
  });
}

async function mountLoadedDictPage(
  permissions: string[] = fullPermissions,
  roles: string[] = ['SUPER_ADMIN'],
): Promise<VueWrapper> {
  const wrapper = mountDictPage(permissions, roles);
  await flushPromises();
  return wrapper;
}

async function mountPageWithSelectedItem(): Promise<VueWrapper> {
  const wrapper = await mountLoadedDictPage();
  await wrapper.find('[data-testid="select-type-10"]').trigger('click');
  await flushPromises();
  return wrapper;
}

describe('DictManagementPage', () => {
  beforeEach(() => {
    setActivePinia(createPinia());

    vi.mocked(loadDictTypes).mockReset();
    vi.mocked(createDictType).mockReset();
    vi.mocked(updateDictType).mockReset();
    vi.mocked(deleteDictType).mockReset();
    vi.mocked(loadDictItems).mockReset();
    vi.mocked(createDictItem).mockReset();
    vi.mocked(updateDictItem).mockReset();
    vi.mocked(deleteDictItem).mockReset();

    vi.mocked(loadDictTypes).mockResolvedValue({
      records: [dictType],
      total: 1,
      page: 1,
      size: 20,
    });
    vi.mocked(loadDictItems).mockResolvedValue({
      records: [dictItem],
      total: 1,
      page: 1,
      size: 20,
    });
    vi.mocked(createDictType).mockResolvedValue({ ...dictType, id: '11', code: 'user-status' });
    vi.mocked(updateDictType).mockResolvedValue(dictType);
    vi.mocked(deleteDictType).mockResolvedValue();
    vi.mocked(createDictItem).mockResolvedValue({ ...dictItem, id: '21', value: 'FEMALE' });
    vi.mocked(updateDictItem).mockResolvedValue(dictItem);
    vi.mocked(deleteDictItem).mockResolvedValue();
  });

  it('renders the dictionary type list', async () => {
    const wrapper = await mountLoadedDictPage();

    expect(wrapper.findComponent(PageHeader).props('title')).toBe('字典管理');
    expect(wrapper.text()).toContain('gender');
    expect(wrapper.text()).toContain('性别');
    expect(wrapper.text()).toContain('2');
    expect(wrapper.find('[data-state="enabled"]').exists()).toBe(true);
  });

  it('ignores stale dictionary type responses', async () => {
    const staleTypePage = createDeferredPage<DictTypeResponse>();
    const latestTypePage = createDeferredPage<DictTypeResponse>();
    vi.mocked(loadDictTypes)
      .mockImplementationOnce(() => staleTypePage.promise)
      .mockImplementationOnce(() => latestTypePage.promise);

    const wrapper = mountDictPage();
    await wrapper.find('input[type="search"]').setValue('user');
    await wrapper.find('form[role="search"]').trigger('submit');

    latestTypePage.resolve({
      records: [secondDictType],
      total: 1,
      page: 1,
      size: 20,
    });
    await flushPromises();
    staleTypePage.resolve({
      records: [dictType],
      total: 1,
      page: 1,
      size: 20,
    });
    await flushPromises();

    expect(wrapper.text()).toContain('用户状态');
    expect(wrapper.text()).not.toContain('性别');
  });

  it('ignores stale item responses after selecting another type', async () => {
    const staleItemPage = createDeferredPage<DictItemResponse>();
    const latestItemPage = createDeferredPage<DictItemResponse>();
    vi.mocked(loadDictTypes).mockResolvedValue({
      records: [dictType, secondDictType],
      total: 2,
      page: 1,
      size: 20,
    });
    vi.mocked(loadDictItems).mockImplementation((typeId: string) =>
      typeId === '10' ? staleItemPage.promise : latestItemPage.promise,
    );

    const wrapper = await mountLoadedDictPage();
    await wrapper.find('[data-testid="select-type-10"]').trigger('click');
    await wrapper.find('[data-testid="select-type-11"]').trigger('click');

    latestItemPage.resolve({
      records: [secondDictItem],
      total: 1,
      page: 1,
      size: 20,
    });
    await flushPromises();
    staleItemPage.resolve({
      records: [dictItem],
      total: 1,
      page: 1,
      size: 20,
    });
    await flushPromises();

    expect(wrapper.text()).toContain('用户状态');
    expect(wrapper.text()).toContain('女');
    expect(wrapper.text()).not.toContain('男');
  });

  it('updates the type request when searching', async () => {
    const wrapper = await mountLoadedDictPage();
    vi.mocked(loadDictTypes).mockClear();

    await wrapper.find('input[type="search"]').setValue('gender');
    await wrapper.find('form[role="search"]').trigger('submit');

    expect(loadDictTypes).toHaveBeenCalledWith({ page: 1, size: 20, keyword: 'gender' });
  });

  it('requests the next type page', async () => {
    vi.mocked(loadDictTypes).mockResolvedValue({
      records: [dictType],
      total: 2,
      page: 1,
      size: 1,
    });
    const wrapper = await mountLoadedDictPage();
    vi.mocked(loadDictTypes).mockClear();

    await wrapper.find('[data-testid="pagination-next"]').trigger('click');

    expect(loadDictTypes).toHaveBeenCalledWith({ page: 2, size: 1 });
  });

  it('creates a dictionary type and shows a success toast', async () => {
    const wrapper = await mountLoadedDictPage();
    vi.mocked(loadDictTypes).mockClear();

    await wrapper.find('[data-testid="create-type"]').trigger('click');
    await wrapper.find('[data-testid="type-code"]').setValue('user-status');
    await wrapper.find('[data-testid="type-name"]').setValue('用户状态');
    await wrapper.find('[data-testid="type-status"]').setValue('0');
    await wrapper.find('[data-testid="type-remark"]').setValue('User status options');
    await wrapper.find('[data-testid="type-form"]').trigger('submit');
    await flushPromises();

    expect(createDictType).toHaveBeenCalledWith({
      code: 'user-status',
      name: '用户状态',
      status: 0,
      remark: 'User status options',
    });
    expect(loadDictTypes).toHaveBeenCalledTimes(1);
    expect(useToast().toasts).toEqual([
      expect.objectContaining({ title: '字典类型已创建', variant: 'success' }),
    ]);
  });

  it('updates a dictionary type and shows a success toast', async () => {
    const wrapper = await mountLoadedDictPage();
    vi.mocked(loadDictTypes).mockClear();

    await wrapper.find('[data-testid="edit-type-10"]').trigger('click');
    await wrapper.find('[data-testid="type-name"]').setValue('用户性别');
    await wrapper.find('[data-testid="type-status"]').setValue('0');
    await wrapper.find('[data-testid="type-form"]').trigger('submit');
    await flushPromises();

    expect(updateDictType).toHaveBeenCalledWith('10', {
      code: 'gender',
      name: '用户性别',
      status: 0,
      remark: 'Global gender dictionary',
    });
    expect(loadDictTypes).toHaveBeenCalledTimes(1);
    expect(useToast().toasts).toEqual([
      expect.objectContaining({ title: '字典类型已更新', variant: 'success' }),
    ]);
  });

  it('deletes a dictionary type after confirmation', async () => {
    const wrapper = await mountLoadedDictPage();
    vi.mocked(loadDictTypes).mockClear();

    await wrapper.find('[data-testid="delete-type-10"]').trigger('click');
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="confirm-title"]').text()).toBe('删除字典类型');
    await wrapper.find('[data-testid="confirm-accept"]').trigger('click');
    await flushPromises();

    expect(deleteDictType).toHaveBeenCalledWith('10');
    expect(loadDictTypes).toHaveBeenCalledTimes(1);
    expect(useToast().toasts).toEqual([
      expect.objectContaining({ title: '字典类型已删除', variant: 'success' }),
    ]);
  });

  it('selects a type and loads its items', async () => {
    const wrapper = await mountPageWithSelectedItem();

    expect(loadDictItems).toHaveBeenCalledWith('10', { page: 1, size: 20 });
    expect(wrapper.text()).toContain('男');
    expect(wrapper.text()).toContain('MALE');
  });

  it('updates the item request when searching', async () => {
    const wrapper = await mountPageWithSelectedItem();
    vi.mocked(loadDictItems).mockClear();

    const itemSearch = wrapper.findAll('input[type="search"]')[1]!;
    await itemSearch.setValue('男');
    await wrapper.findAll('form[role="search"]')[1]!.trigger('submit');

    expect(loadDictItems).toHaveBeenCalledWith('10', { page: 1, size: 20, keyword: '男' });
  });

  it('requests the next item page', async () => {
    vi.mocked(loadDictItems).mockResolvedValue({
      records: [dictItem],
      total: 2,
      page: 1,
      size: 1,
    });
    const wrapper = await mountPageWithSelectedItem();
    vi.mocked(loadDictItems).mockClear();

    const itemPagination = wrapper.findAll('[data-testid="pagination-next"]')[1]!;
    await itemPagination.trigger('click');

    expect(loadDictItems).toHaveBeenCalledWith('10', { page: 2, size: 1 });
  });

  it('creates a dictionary item and shows a success toast', async () => {
    const wrapper = await mountPageWithSelectedItem();
    vi.mocked(loadDictItems).mockClear();

    await wrapper.find('[data-testid="create-item"]').trigger('click');
    await wrapper.find('[data-testid="item-label"]').setValue('女');
    await wrapper.find('[data-testid="item-value"]').setValue('FEMALE');
    await wrapper.find('[data-testid="item-sort"]').setValue('2');
    await wrapper.find('[data-testid="item-status"]').setValue('0');
    await wrapper.find('[data-testid="item-remark"]').setValue('Female option');
    await wrapper.find('[data-testid="item-form"]').trigger('submit');
    await flushPromises();

    expect(createDictItem).toHaveBeenCalledWith('10', {
      label: '女',
      value: 'FEMALE',
      sort: 2,
      status: 0,
      remark: 'Female option',
    });
    expect(loadDictItems).toHaveBeenCalledTimes(1);
    expect(useToast().toasts).toEqual([
      expect.objectContaining({ title: '字典项已创建', variant: 'success' }),
    ]);
  });

  it('rejects dictionary item values outside the backend value pattern', async () => {
    const wrapper = await mountPageWithSelectedItem();

    await wrapper.find('[data-testid="create-item"]').trigger('click');
    await wrapper.find('[data-testid="item-label"]').setValue('女性');
    await wrapper.find('[data-testid="item-value"]').setValue('bad value!');
    await wrapper.find('[data-testid="item-form"]').trigger('submit');
    await flushPromises();

    expect(createDictItem).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="item-form-error"]').text())
      .toBe('字典项值仅支持 1-64 位英文字母、数字、下划线或连字符');
    expect(wrapper.find('[data-testid="item-form"]').exists()).toBe(true);
  });

  it('updates a dictionary item and shows a success toast', async () => {
    const wrapper = await mountPageWithSelectedItem();
    vi.mocked(loadDictItems).mockClear();

    await wrapper.find('[data-testid="edit-item-20"]').trigger('click');
    await wrapper.find('[data-testid="item-label"]').setValue('男性');
    await wrapper.find('[data-testid="item-sort"]').setValue('2');
    await wrapper.find('[data-testid="item-status"]').setValue('0');
    await wrapper.find('[data-testid="item-form"]').trigger('submit');
    await flushPromises();

    expect(updateDictItem).toHaveBeenCalledWith('10', '20', {
      label: '男性',
      value: 'MALE',
      sort: 2,
      status: 0,
      remark: 'Male option',
    });
    expect(loadDictItems).toHaveBeenCalledTimes(1);
    expect(useToast().toasts).toEqual([
      expect.objectContaining({ title: '字典项已更新', variant: 'success' }),
    ]);
  });

  it('deletes a dictionary item after confirmation', async () => {
    const wrapper = await mountPageWithSelectedItem();
    vi.mocked(loadDictItems).mockClear();

    await wrapper.find('[data-testid="delete-item-20"]').trigger('click');
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="confirm-title"]').text()).toBe('删除字典项');
    await wrapper.find('[data-testid="confirm-accept"]').trigger('click');
    await flushPromises();

    expect(deleteDictItem).toHaveBeenCalledWith('10', '20');
    expect(loadDictItems).toHaveBeenCalledTimes(1);
    expect(useToast().toasts).toEqual([
      expect.objectContaining({ title: '字典项已删除', variant: 'success' }),
    ]);
  });

  it('renders duplicate dictionary type API errors inline', async () => {
    const wrapper = await mountLoadedDictPage();
    vi.mocked(createDictType).mockRejectedValue(new Error('COMMON_0002: 字典编码已存在'));

    await wrapper.find('[data-testid="create-type"]').trigger('click');
    await wrapper.find('[data-testid="type-code"]').setValue('gender');
    await wrapper.find('[data-testid="type-name"]').setValue('性别重复');
    await wrapper.find('[data-testid="type-form"]').trigger('submit');
    await flushPromises();

    expect(wrapper.find('[data-testid="type-form-error"]').text())
      .toContain('COMMON_0002: 字典编码已存在');
    expect(wrapper.find('[data-testid="form-drawer"]').exists()).toBe(true);
  });

  it('renders duplicate dictionary item API errors inline', async () => {
    const wrapper = await mountPageWithSelectedItem();
    vi.mocked(createDictItem).mockRejectedValue(new Error('COMMON_0002: 字典项值已存在'));

    await wrapper.find('[data-testid="create-item"]').trigger('click');
    await wrapper.find('[data-testid="item-label"]').setValue('男性');
    await wrapper.find('[data-testid="item-value"]').setValue('MALE');
    await wrapper.find('[data-testid="item-form"]').trigger('submit');
    await flushPromises();

    expect(wrapper.find('[data-testid="item-form-error"]').text())
      .toContain('COMMON_0002: 字典项值已存在');
    expect(wrapper.find('[data-testid="form-drawer"]').exists()).toBe(true);
  });

  it('hides mutating actions from view-only users', async () => {
    const wrapper = await mountLoadedDictPage(
      ['system:dict:list', 'system:dict-item:list'],
      ['USER'],
    );

    expect(wrapper.find('[data-testid="create-type"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="edit-type-10"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="delete-type-10"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="select-type-10"]').exists()).toBe(true);

    await wrapper.find('[data-testid="select-type-10"]').trigger('click');
    await flushPromises();

    expect(wrapper.find('[data-testid="create-item"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="edit-item-20"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="delete-item-20"]').exists()).toBe(false);
  });

  it('uses the workbench design-system components', async () => {
    const wrapper = await mountLoadedDictPage();

    expect(wrapper.findComponent(PageHeader).exists()).toBe(true);
    expect(wrapper.findAllComponents(DataToolbar)).toHaveLength(2);
    expect(wrapper.findAll('form[role="search"]')).toHaveLength(2);
    expect(wrapper.findComponent(StatusBadge).exists()).toBe(true);
    expect(wrapper.findComponent(StateMessage).exists()).toBe(true);
    expect(wrapper.findAll('[data-testid="create-type"]')).toHaveLength(1);

    await wrapper.find('[data-testid="select-type-10"]').trigger('click');
    await flushPromises();
    expect(wrapper.findAllComponents(DataTable)).toHaveLength(2);
    expect(wrapper.findAllComponents(PaginationBar)).toHaveLength(2);

    await wrapper.find('[data-testid="create-type"]').trigger('click');
    expect(wrapper.findComponent(FormDrawerStub).exists()).toBe(true);
    expect(wrapper.find('[data-testid="form-drawer"]').exists()).toBe(true);

    await wrapper.find('[data-testid="delete-type-10"]').trigger('click');
    expect(wrapper.findComponent(ConfirmDialogStub).exists()).toBe(true);
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(true);
  });
});
